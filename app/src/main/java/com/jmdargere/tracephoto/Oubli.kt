package com.jmdargere.tracephoto

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import java.util.Calendar

/**
 * « Tu as oublié la trace ? » : toutes les 30 min environ (de 7 h à 22 h), l'appli regarde où est le téléphone.
 * S'il a parcouru plus de 1,5 km depuis la dernière fois alors qu'aucune trace ne tourne, une notification propose
 * de la démarrer (au plus une fois toutes les 3 h). Rien n'est enregistré à part la dernière position vue.
 * Il faut la position « Toujours autoriser » pour que ça marche quand l'appli est fermée.
 */
class Oubli : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val sp = c.getSharedPreferences("trace", Context.MODE_PRIVATE)
        if (!sp.getBoolean("oubli", true)) return
        if (TraceService.actif) { sp.edit().remove("oubli_t").apply(); return }
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (h < 7 || h >= 22) { sp.edit().remove("oubli_t").apply(); return }
        val fin = goAsync()
        position(c) { l -> try { android.util.Log.i("TracePhoto", "oubli : position " + (l?.let { "${it.provider} ${it.latitude},${it.longitude}" } ?: "introuvable")); if (l != null) comparer(c, l) } finally { fin.finish() } }
    }

    companion object {
        const val DISTANCE_M = 1500f
        private const val NOTIF = 78

        fun armer(c: Context) {
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(c, 31, Intent(c, Oubli::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            am.cancel(pi)
            if (!c.getSharedPreferences("trace", Context.MODE_PRIVATE).getBoolean("oubli", true)) return
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_HALF_HOUR, AlarmManager.INTERVAL_HALF_HOUR, pi)
        }

        fun toujoursAutorise(c: Context) = c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

        /** Position récente : la dernière connue si elle a moins de 2 min, sinon une demande rapide (réseau, peu de batterie). */
        @SuppressLint("MissingPermission")
        private fun position(c: Context, rendu: (Location?) -> Unit) {
            if (c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) { rendu(null); return }
            val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            try {
                val recente = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                    .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (_: Exception) { null } }
                    .filter { System.currentTimeMillis() - it.time < 2 * 60_000L }.maxByOrNull { it.time }
                if (recente != null || Build.VERSION.SDK_INT < 30) { rendu(recente); return }
                // d'abord la position économe (fusionnée ou réseau), puis le GPS si elle ne répond pas
                val essais = ArrayList<Pair<String, Long>>()
                if (Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER) && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) essais.add(LocationManager.FUSED_PROVIDER to 12_000L)
                else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) essais.add(LocationManager.NETWORK_PROVIDER to 12_000L)
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) essais.add(LocationManager.GPS_PROVIDER to 25_000L)
                demander(c, lm, essais, rendu)
            } catch (e: Exception) { android.util.Log.w("TracePhoto", "oubli : " + e); rendu(null) }
        }

        @SuppressLint("MissingPermission")
        private fun demander(c: Context, lm: LocationManager, essais: List<Pair<String, Long>>, rendu: (Location?) -> Unit) {
            if (essais.isEmpty()) { rendu(null); return }
            val (p, delai) = essais[0]
            val annule = CancellationSignal()
            var fait = false
            val hd = android.os.Handler(android.os.Looper.getMainLooper())
            fun suite(l: Location?) { if (fait) return; fait = true
                if (l != null) rendu(l) else try { demander(c, lm, essais.drop(1), rendu) } catch (_: Exception) { rendu(null) } }
            hd.postDelayed({ if (!fait) { annule.cancel(); suite(null) } }, delai)
            try { lm.getCurrentLocation(p, annule, c.mainExecutor) { l -> suite(l) } } catch (_: Exception) { suite(null) }
        }

        /** Compare avec la position précédente ; prévient si le téléphone s'est beaucoup déplacé sans trace. */
        fun comparer(c: Context, l: Location) {
            val sp = c.getSharedPreferences("trace", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val t0 = sp.getLong("oubli_t", 0L)
            val ok = t0 > 0 && now - t0 < 90 * 60_000L
            if (ok) {
                val r = FloatArray(1)
                Location.distanceBetween(sp.getFloat("oubli_lat", 0f).toDouble(), sp.getFloat("oubli_lon", 0f).toDouble(), l.latitude, l.longitude, r)
                if (r[0] > DISTANCE_M && !TraceService.actif && now - sp.getLong("oubli_notif", 0L) > 3 * 3600_000L) {
                    sp.edit().putLong("oubli_notif", now).apply()
                    notifier(c, r[0])
                }
            }
            sp.edit().putLong("oubli_t", now).putFloat("oubli_lat", l.latitude.toFloat()).putFloat("oubli_lon", l.longitude.toFloat()).apply()
        }

        private fun notifier(c: Context, m: Float) {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("oubli", T.t("oubli_canal"), NotificationManager.IMPORTANCE_HIGH))
            val pi = PendingIntent.getActivity(c, 8, Intent(c, MainActivity::class.java).setAction("com.jmdargere.tracephoto.DEMARRER"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = Notification.Builder(c, "oubli").setSmallIcon(R.drawable.ic_fg)
                .setContentTitle(T.t("oubli_titre")).setContentText(T.f("oubli_txt", m / 1000f))
                .setStyle(Notification.BigTextStyle().bigText(T.f("oubli_txt", m / 1000f)))
                .setContentIntent(pi).setAutoCancel(true)
                .addAction(Notification.Action.Builder(null, T.t("go"), pi).build()).build()
            Trace.evt(c, "alerte « trace oubliée » (%.1f km sans trace)".format(java.util.Locale.US, m / 1000f))
            try { nm.notify(NOTIF, n) } catch (_: Exception) {}
        }

        fun effacerNotif(c: Context) { try { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIF) } catch (_: Exception) {} }
    }
}
