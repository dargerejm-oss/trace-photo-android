package com.jmdargere.tracephoto

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mise à jour en un geste : à l'ouverture (au plus toutes les 10 minutes), l'appli lit sur GitHub le petit fichier version.json
 * publié avec l'APK. Aucune donnée personnelle n'est envoyée. Si une version plus récente existe, un bandeau orange propose
 * de l'installer : l'appli télécharge elle-même le fichier et lance l'installation d'Android. En cas d'échec : le navigateur.
 */
object MiseAJour {
    private const val DEPOT = "https://github.com/dargerejm-oss/trace-photo-android/releases/latest/download/"
    /** La version d'essai se met a jour avec l'APK d'essai. */
    val LIEN_APK: String get() = DEPOT + if (Essai.actif) "TRACE_PHOTO_TEST_30_JOURS.apk" else "TRACE_PHOTO.apk"

    fun codeActuel(c: Context): Long = try { c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode } catch (_: Exception) { 0L }

    /** Nom de la nouvelle version (ex. "4.1"), ou null si l'appli est à jour (ou pas d'internet). */
    fun verifier(c: Context, forcer: Boolean = false): String? {
        val p = c.getSharedPreferences("mise_a_jour", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val actuel = codeActuel(c)
        if (!forcer && now - p.getLong("dernier", 0) < 10L * 60 * 1000)
            return p.getString("nouvelle", null)?.takeIf { p.getLong("code", 0) > actuel }
        return try {
            val cx = URL(DEPOT + "version.json").openConnection() as HttpURLConnection
            cx.connectTimeout = 8000; cx.readTimeout = 8000; cx.instanceFollowRedirects = true
            val js = JSONObject(cx.inputStream.bufferedReader().use { it.readText() })
            val code = js.optLong("versionCode"); val nom = js.optString("versionName")
            p.edit().putLong("dernier", now).putLong("code", code).putString("nouvelle", nom).apply()
            nom.takeIf { code > actuel }
        } catch (_: Exception) { null }
    }

    /** Télécharge l'APK dans le cache de l'appli ; progress(pourcentage). */
    fun telecharger(c: Context, progress: (Int) -> Unit): File {
        val d = File(c.cacheDir, "maj").apply { mkdirs() }
        d.listFiles()?.forEach { it.delete() }
        val f = File(d, "TRACE_PHOTO.apk")
        val cx = URL(LIEN_APK).openConnection() as HttpURLConnection
        cx.connectTimeout = 15000; cx.readTimeout = 30000; cx.instanceFollowRedirects = true
        if (cx.responseCode != 200) throw IllegalStateException("HTTP " + cx.responseCode)
        val total = cx.contentLengthLong
        cx.inputStream.use { i -> f.outputStream().use { o ->
            val buf = ByteArray(64 * 1024); var lu = 0L; var der = -1
            while (true) { val n = i.read(buf); if (n < 0) break; o.write(buf, 0, n); lu += n
                val pct = if (total > 0) (100 * lu / total).toInt() else 50
                if (pct != der) { der = pct; progress(pct) } }
        } }
        if (total > 0 && f.length() != total) throw IllegalStateException("téléchargement incomplet")
        return f
    }

    /** Donne le fichier à l'installateur d'Android, qui demande la confirmation. */
    fun installer(c: Context, f: File) {
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(c.packageName)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            f.inputStream().use { i -> s.openWrite("TRACE_PHOTO", 0, f.length()).use { o -> i.copyTo(o); s.fsync(o) } }
            val pend = PendingIntent.getBroadcast(c, id, Intent(c, Recepteur::class.java).setPackage(c.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(pend.intentSender)
        }
    }

    /** Ouvre le lien de l'APK dans le navigateur (solution de secours). */
    fun navigateur(c: Context) {
        try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LIEN_APK)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    /** Réponse de l'installateur : on ouvre sa fenêtre de confirmation, ou on explique l'échec. */
    class Recepteur : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (val st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION") val ok = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                    ok.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { c.startActivity(ok) } catch (_: Exception) { navigateur(c) }
                }
                PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> {}
                PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                    Toast.makeText(c, T.t("maj_signature"), Toast.LENGTH_LONG).show()
                else -> { Trace.evt(c, "mise à jour : échec de l'installation ($st)"); Toast.makeText(c, T.t("maj_echec"), Toast.LENGTH_LONG).show(); navigateur(c) }
            }
        }
    }
}
