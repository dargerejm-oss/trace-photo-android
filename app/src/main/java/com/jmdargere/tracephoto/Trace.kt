package com.jmdargere.tracephoto

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Un point de la trace : temps en millisecondes UTC. */
class Pt(val t: Long, val lat: Double, val lon: Double, val ele: Double?)

object Trace {
    private val iso = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }
    private val rx = Regex("""<trkpt lat="([-0-9.]+)" lon="([-0-9.]+)">(?:<ele>([-0-9.]+)</ele>)?<time>([^<]+)</time>""")

    /** Historique des événements de la trace (démarrage, arrêt, coupure Android, reprise). */
    fun evt(c: Context, msg: String) {
        try { val f = File(c.filesDir, "evenements.log"); if (f.exists() && f.length() > 60_000) f.writeText(f.readLines().takeLast(200).joinToString("\n") + "\n")
            f.appendText(SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date()) + "  " + msg + "\n") } catch (_: Exception) {}
    }
    fun lireEvt(c: Context): String = try { File(c.filesDir, "evenements.log").readLines().takeLast(60).reversed().joinToString("\n") } catch (_: Exception) { "" }

    /** Marques manuelles « 📍 ici » (position du téléphone au moment de l'appui). */
    fun marquer(c: Context, lat: Double, lon: Double, t: Long) { try { File(c.filesDir, "marques.tsv").appendText("$t\t$lat\t$lon\n") } catch (_: Exception) {} }
    fun marques(c: Context): List<Wp> = try { File(c.filesDir, "marques.tsv").readLines().mapNotNull { l -> val p = l.split('\t'); if (p.size == 3) Wp("📍 " + SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(p[0].toLong())), p[1].toDouble(), p[2].toDouble(), p[0].toLong(), "Marque manuelle") else null } } catch (_: Exception) { emptyList() }

    fun dir(c: Context): File = File(c.filesDir, "traces").also { it.mkdirs() }

    fun nouveauFichier(c: Context): File {
        val n = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val f = File(dir(c), "trace_$n.gpx")
        f.writeText("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"TRACE PHOTO par JM.DARGERE\" xmlns=\"http://www.topografix.com/GPX/1/1\"><trk><name>$n</name><trkseg>\n")
        return f
    }

    fun ajouter(f: File, lat: Double, lon: Double, ele: Double?, t: Long) {
        val e = if (ele != null) "<ele>%.1f</ele>".format(Locale.US, ele) else ""
        f.appendText("<trkpt lat=\"%.6f\" lon=\"%.6f\">%s<time>%s</time></trkpt>\n".format(Locale.US, lat, lon, e, iso.get()!!.format(Date(t))))
    }

    /** Nombre de points de trace d'un jour local (yyyy-MM-dd). */
    fun compterJour(c: Context, cle: String): Int = lireTout(c).count { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it.t)) == cle }

    /** Supprime de la trace (seulement) les points d'un jour local. Les photos ne sont pas touchées. Retourne le nombre de points supprimés. */
    fun supprimerJour(c: Context, cle: String): Int {
        val jf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        var n = 0
        dir(c).listFiles { x -> x.name.endsWith(".gpx") }?.forEach { f ->
            try {
                val lignes = f.readLines(); var touche = false; var reste = 0
                val sortie = lignes.filter { l ->
                    val m = rx.find(l)
                    if (m == null) true else {
                        val t = try { iso.get()!!.parse(m.groupValues[4])!!.time } catch (_: Exception) { 0L }
                        if (jf.format(Date(t)) == cle) { n++; touche = true; false } else { reste++; true }
                    }
                }
                if (touche) { if (reste == 0) f.delete() else f.writeText(sortie.joinToString("\n") + "\n") }
            } catch (_: Exception) {}
        }
        return n
    }

    fun lireFichierCompte(f: File): Int = try { rx.findAll(f.readText()).count() } catch (_: Exception) { 0 }

    fun fermer(f: File) {
        if (f.exists() && !f.readText().contains("</gpx>")) f.appendText("</trkseg></trk></gpx>\n")
    }

    /** Copie la trace dans Documents/TRACE_PHOTO (visible depuis le gestionnaire de fichiers). */
    fun exporter(c: Context, f: File): android.net.Uri? {
        try {
            if (Build.VERSION.SDK_INT < 29 || !f.exists()) return null
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/gpx+xml")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/TRACE_PHOTO")
            }
            val u = c.contentResolver.insert(MediaStore.Files.getContentUri("external"), v) ?: return null
            c.contentResolver.openOutputStream(u)?.use { it.write(f.readBytes()) }
            return u
        } catch (_: Exception) { return null }
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;")

    /** GPX de visualisation : la trace + un repère par photo géolocalisée. Retourne son Uri (Documents/TRACE_PHOTO). */
    private fun ecrireGpx(c: Context, contenu: String, prefixe: String = "photos_", fixe: Boolean = false): android.net.Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        val n = if (fixe) "$prefixe.gpx" else prefixe + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".gpx"
        return try {
            // supprime les anciennes cartes photos_*.gpx (copies jetables) pour ne garder que la nouvelle
            try { c.contentResolver.delete(MediaStore.Files.getContentUri("external"), "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf(prefixe + "%.gpx", "Documents/TRACE_PHOTO/")) } catch (_: Exception) {}
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, n)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/gpx+xml")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/TRACE_PHOTO")
            }
            val u = c.contentResolver.insert(MediaStore.Files.getContentUri("external"), v)
            u?.let { c.contentResolver.openOutputStream(it)?.use { o -> o.write(contenu.toByteArray()) } }
            u
        } catch (_: Exception) { null }
    }

    /** Carte d'un import : trace réelle + points des photos importées. */
    fun exporterVisu(c: Context, pts: List<Pt>, wpts: List<Wp>): android.net.Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        val fmt = iso.get()!!
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"TRACE PHOTO par JM.DARGERE\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        for (w in wpts + marques(c)) sb.append("<wpt lat=\"%.6f\" lon=\"%.6f\"><time>%s</time><name>%s</name><desc>%s</desc></wpt>\n".format(Locale.US, w.lat, w.lon, fmt.format(Date(w.t)), esc(w.nom), esc(w.desc)))
        sb.append("<trk><name>Trace</name><trkseg>\n")
        for (p in pts) sb.append("<trkpt lat=\"%.6f\" lon=\"%.6f\"><time>%s</time></trkpt>\n".format(Locale.US, p.lat, p.lon, fmt.format(Date(p.t))))
        sb.append("</trkseg></trk></gpx>\n")
        return ecrireGpx(c, sb.toString())
    }

    /** Carnet de voyage : un point par photo restante (nom = jour + heure), et un parcours par jour reliant les photos. */
    fun exporterCarnet(c: Context, photos: List<Wp>, trace: List<Pt> = emptyList(), prefixe: String = "photos_"): android.net.Uri? {
        val fmt = iso.get()!!
        val jour = SimpleDateFormat("yyyy-MM-dd", Locale.US); val heure = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)
        val l = photos.sortedBy { it.t }
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"TRACE PHOTO par JM.DARGERE\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        for (w in l) sb.append("<wpt lat=\"%.6f\" lon=\"%.6f\"><time>%s</time><name>%s</name><desc>%s</desc></wpt>\n".format(Locale.US, w.lat, w.lon, fmt.format(Date(w.t)), esc(heure.format(Date(w.t))), esc((w.desc + "\n" + w.nom).trim())))
        for ((j, v) in l.groupBy { jour.format(Date(it.t)) }) {
            if (v.size < 2 || !trace.isEmpty()) continue
            sb.append("<trk><name>%s</name><trkseg>\n".format(esc(j)))
            for (w in v) sb.append("<trkpt lat=\"%.6f\" lon=\"%.6f\"><time>%s</time></trkpt>\n".format(Locale.US, w.lat, w.lon, fmt.format(Date(w.t))))
            sb.append("</trkseg></trk>\n")
        }
        if (trace.isNotEmpty()) {
            // vraie trace GPS : un nouveau segment à chaque coupure de plus de 15 min (pas de ligne droite à travers les trous)
            sb.append("<trk><name>Trace GPS réelle</name>\n")
            var prec = -1L; var ouvert = false
            for (p in trace.sortedBy { it.t }) {
                if (!ouvert || p.t - prec > 900_000) { if (ouvert) sb.append("</trkseg>\n"); sb.append("<trkseg>\n"); ouvert = true }
                sb.append("<trkpt lat=\"%.6f\" lon=\"%.6f\"><time>%s</time></trkpt>\n".format(Locale.US, p.lat, p.lon, fmt.format(Date(p.t))))
                prec = p.t
            }
            if (ouvert) sb.append("</trkseg>\n")
            sb.append("</trk>\n")
        }
        sb.append("</gpx>\n")
        return ecrireGpx(c, sb.toString(), prefixe)
    }

    /** Jours (yyyy-MM-dd, du plus récent au plus ancien) avec leur nombre de points. */
    fun jours(c: Context): List<Pair<String, Int>> {
        val jf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return lireTout(c).groupingBy { jf.format(Date(it.t)) }.eachCount().toSortedMap(compareByDescending { it }).map { it.key to it.value }
    }

    /** Distance parcourue (km) le long des points, sans compter les trous de plus de 15 min. */
    fun km(p: List<Pt>): Double {
        var s = 0.0
        for (i in 1 until p.size) { if (p[i].t - p[i - 1].t > 900_000) continue
            val r = FloatArray(1); android.location.Location.distanceBetween(p[i - 1].lat, p[i - 1].lon, p[i].lat, p[i].lon, r); s += r[0] }
        return s / 1000.0
    }

    /** Fichier GPX standard (Lightroom, cartes en ligne…) de la trace d'un jour (yyyy-MM-dd) ou de toutes les traces (jour = null).
     *  Écrit dans Documents/TRACE_PHOTO ; un nouveau segment à chaque coupure de plus de 15 min. */
    fun exporterGpx(c: Context, jour: String?, jours: Collection<String>? = null): android.net.Uri? {
        val jf = SimpleDateFormat("yyyy-MM-dd", Locale.US); val fmt = iso.get()!!
        val pts = lireTout(c).filter { val k = jf.format(Date(it.t)); if (jours != null) k in jours else (jour == null || k == jour) }
        if (pts.isEmpty()) return null
        val de = jf.format(Date(pts.first().t)); val a = jf.format(Date(pts.last().t))
        val nom = when { jours != null -> if (de == a) "TRACE_voyage_$de" else "TRACE_voyage_${de}_au_$a"; jour != null -> "TRACE_$jour"; else -> "TRACE_complete_${de}_au_$a" }
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"TRACE PHOTO par JM.DARGERE\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        sb.append("<metadata><name>").append(esc(nom)).append("</name></metadata>\n<trk><name>").append(esc(nom)).append("</name>\n")
        var prec = -1L; var ouvert = false
        for (p in pts) {
            if (!ouvert || p.t - prec > 900_000) { if (ouvert) sb.append("</trkseg>\n"); sb.append("<trkseg>\n"); ouvert = true }
            val e = if (p.ele != null) "<ele>%.1f</ele>".format(Locale.US, p.ele) else ""
            sb.append("<trkpt lat=\"%.6f\" lon=\"%.6f\">%s<time>%s</time></trkpt>\n".format(Locale.US, p.lat, p.lon, e, fmt.format(Date(p.t))))
            prec = p.t
        }
        if (ouvert) sb.append("</trkseg>\n")
        sb.append("</trk>\n</gpx>\n")
        return ecrireGpx(c, sb.toString(), nom, fixe = true)
    }

    /** Points d'un seul fichier de trace. */
    fun lireFichier(f: File): List<Pt> {
        val fmt = iso.get()!!
        return try { rx.findAll(f.readText()).mapNotNull { m -> fmt.parse(m.groupValues[4])?.time?.let { Pt(it, m.groupValues[1].toDouble(), m.groupValues[2].toDouble(), m.groupValues[3].toDoubleOrNull()) } }.toList() } catch (_: Exception) { emptyList() }
    }

    fun lireTout(c: Context): List<Pt> {
        val out = ArrayList<Pt>()
        val fmt = iso.get()!!
        for (f in dir(c).listFiles { x -> x.name.endsWith(".gpx") } ?: emptyArray()) {
            try {
                for (m in rx.findAll(f.readText())) {
                    val t = fmt.parse(m.groupValues[4])?.time ?: continue
                    out.add(Pt(t, m.groupValues[1].toDouble(), m.groupValues[2].toDouble(), m.groupValues[3].toDoubleOrNull()))
                }
            } catch (_: Exception) {}
        }
        out.sortBy { it.t }
        return out
    }

    /** Position à l'instant t : interpolée entre deux points proches, sinon le point le plus proche (5 min max). */
    fun position(pts: List<Pt>, t: Long): Pt? {
        if (pts.isEmpty()) return null
        var lo = 0; var hi = pts.size - 1
        if (t < pts[0].t) return if (pts[0].t - t <= 300_000) pts[0] else null
        if (t > pts[hi].t) return if (t - pts[hi].t <= 300_000) pts[hi] else null
        while (hi - lo > 1) { val mid = (lo + hi) / 2; if (pts[mid].t <= t) lo = mid else hi = mid }
        val a = pts[lo]; val b = pts[hi]
        val gap = b.t - a.t
        if (gap <= 900_000) {
            if (gap == 0L) return a
            val k = (t - a.t).toDouble() / gap
            val ele = if (a.ele != null && b.ele != null) a.ele + (b.ele - a.ele) * k else null
            return Pt(t, a.lat + (b.lat - a.lat) * k, a.lon + (b.lon - a.lon) * k, ele)
        }
        val da = t - a.t; val db = b.t - t
        return if (minOf(da, db) <= 300_000) (if (da <= db) a else b) else null
    }
}
