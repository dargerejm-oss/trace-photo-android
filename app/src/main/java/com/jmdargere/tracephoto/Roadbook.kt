package com.jmdargere.tracephoto

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Roadbook : un beau PDF du dernier voyage, en un seul bouton.
 * Couverture (carte du voyage, dates, km, photos), puis pour chaque jour : la carte du trajet avec les photos numérotées,
 * les chiffres du jour, les étapes traversées et les plus belles photos (les plus nettes, sans doublons).
 * Fond de carte : tuiles OpenStreetMap téléchargées à la création (peu de tuiles, gardées en cache, mention « © OpenStreetMap »).
 */
object Roadbook {
    private const val UA = "TracePhoto/4.1 (Android; roadbook; +https://github.com/dargerejm-oss/trace-photo-android)"
    private const val W = 595; private const val H = 842; private const val M = 36   // A4 en points
    private const val ROUGE = 0xFFC62828.toInt(); private const val BLEU = 0xFF1565C0.toInt(); private const val GRIS = 0xFF546E7A.toInt(); private const val NOIR = 0xFF263238.toInt()

    class Photo(val e: Entree, var nettete: Double = 0.0, var empreinte: Long = 0L)
    class Jour(val cle: String, val pts: List<Pt>, val photos: List<Entree>)
    class Voyage(val jours: List<Jour>) {
        val nbPhotos get() = jours.sumOf { it.photos.size }
        val km get() = jours.sumOf { Trace.km(it.pts) }
    }

    private val jf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val hf = SimpleDateFormat("HH:mm", Locale.FRANCE)

    /** Le dernier voyage : les jours (avec trace ou photos) qui se suivent, avec au plus 2 jours de pause, jusqu'au plus récent. */
    fun dernierVoyage(c: Context): Voyage? {
        val pts = Trace.lireTout(c).groupBy { jf.format(Date(it.t)) }
        val ph = Journal.vivantes(c).filter { it.jpeg && it.t > 0 }.groupBy { jf.format(Date(it.t)) }
        val cles = (pts.keys + ph.keys).sortedDescending()
        if (cles.isEmpty()) return null
        val garde = ArrayList<String>(); garde.add(cles[0])
        for (k in cles.drop(1)) {
            val ecart = ((jf.parse(garde.last())!!.time - jf.parse(k)!!.time) / 86_400_000L)
            if (ecart <= 3 && garde.size < 31) garde.add(k) else break
        }
        return Voyage(garde.reversed().map { k -> Jour(k, pts[k] ?: emptyList(), (ph[k] ?: emptyList()).sortedBy { it.t }) })
    }

    fun periode(v: Voyage): String {
        val f = SimpleDateFormat("d MMMM yyyy", Locale.FRANCE)
        val a = jf.parse(v.jours.first().cle)!!; val b = jf.parse(v.jours.last().cle)!!
        return if (v.jours.size == 1) "le " + f.format(a) else "du " + f.format(a) + " au " + f.format(b)
    }

    // ---------- carte ----------
    private fun px(lon: Double, z: Int) = (lon + 180.0) / 360.0 * 256.0 * (1 shl z)
    private fun py(lat: Double, z: Int): Double { val r = Math.toRadians(lat.coerceIn(-85.0, 85.0))
        return (1.0 - Math.log(Math.tan(r) + 1.0 / Math.cos(r)) / Math.PI) / 2.0 * 256.0 * (1 shl z) }

    private fun tuile(c: Context, z: Int, x: Int, y: Int): Bitmap? {
        val f = File(c.cacheDir, "tuiles/$z/$x/$y.png")
        if (f.exists() && f.length() > 100 && System.currentTimeMillis() - f.lastModified() < 30L * 86_400_000L) return BitmapFactory.decodeFile(f.absolutePath)
        return try {
            val cx = URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection
            cx.setRequestProperty("User-Agent", UA); cx.connectTimeout = 10_000; cx.readTimeout = 15_000
            if (cx.responseCode != 200) return null
            f.parentFile?.mkdirs()
            cx.inputStream.use { i -> f.outputStream().use { i.copyTo(it) } }
            BitmapFactory.decodeFile(f.absolutePath)
        } catch (_: Exception) { null }
    }

    /** Dessine une carte : fond OSM, trace, petites pastilles (toutes les photos), repères numérotés (photos choisies). */
    fun carte(c: Context, w: Int, h: Int, pts: List<Pt>, numeros: List<Pair<Double, Double>>, points: List<Pair<Double, Double>>): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp); cv.drawColor(0xFFE8EEF0.toInt())
        val lats = pts.map { it.lat } + numeros.map { it.first } + points.map { it.first }
        val lons = pts.map { it.lon } + numeros.map { it.second } + points.map { it.second }
        if (lats.isEmpty()) return bmp
        var z = 16
        while (z > 2) {
            val bw = px(lons.max(), z) - px(lons.min(), z); val bh = py(lats.min(), z) - py(lats.max(), z)
            if (bw <= w * 0.82 && bh <= h * 0.78) break
            z--
        }
        val cxp = (px(lons.max(), z) + px(lons.min(), z)) / 2; val cyp = (py(lats.min(), z) + py(lats.max(), z)) / 2
        val gauche = cxp - w / 2.0; val haut = cyp - h / 2.0
        val n = 1 shl z; var ok = 0; var total = 0
        for (tx in Math.floor(gauche / 256).toInt()..Math.floor((gauche + w) / 256).toInt())
            for (ty in Math.floor(haut / 256).toInt()..Math.floor((haut + h) / 256).toInt()) {
                if (ty < 0 || ty >= n) continue
                total++
                val t = tuile(c, z, ((tx % n) + n) % n, ty) ?: continue
                ok++
                cv.drawBitmap(t, (tx * 256 - gauche).toFloat(), (ty * 256 - haut).toFloat(), null)
            }
        // la trace (un segment par période continue)
        fun X(lon: Double) = (px(lon, z) - gauche).toFloat()
        fun Y(lat: Double) = (py(lat, z) - haut).toFloat()
        val chemin = Path(); var prec = -1L
        for (p in pts) { if (prec < 0 || p.t - prec > 900_000) chemin.moveTo(X(p.lon), Y(p.lat)) else chemin.lineTo(X(p.lon), Y(p.lat)); prec = p.t }
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 9f; color = Color.WHITE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val trait = Paint(halo).apply { strokeWidth = 5f; color = ROUGE }
        cv.drawPath(chemin, halo); cv.drawPath(chemin, trait)
        val pt = Paint(Paint.ANTI_ALIAS_FLAG)
        for ((la, lo) in points) { pt.color = Color.WHITE; cv.drawCircle(X(lo), Y(la), 6f, pt); pt.color = BLEU; cv.drawCircle(X(lo), Y(la), 4f, pt) }
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 17f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        for ((i, q) in numeros.withIndex()) {
            val x = X(q.second); val y = Y(q.first)
            pt.color = Color.WHITE; cv.drawCircle(x, y, 17f, pt); pt.color = NOIR; cv.drawCircle(x, y, 14f, pt)
            cv.drawText((i + 1).toString(), x, y + 6f, txt)
        }
        // mention obligatoire
        val m = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 15f; color = NOIR }
        val s = if (total > 0 && ok == 0) "Fond de carte indisponible (pas d'internet)" else "© OpenStreetMap"
        val lw = m.measureText(s)
        pt.color = 0xDDFFFFFF.toInt(); cv.drawRect(w - lw - 12f, h - 24f, w.toFloat(), h.toFloat(), pt)
        cv.drawText(s, w - lw - 6f, h - 7f, m)
        return bmp
    }

    // ---------- photos ----------
    private fun miniature(c: Context, e: Entree, cote: Int): Bitmap? = try { c.contentResolver.loadThumbnail(Uri.parse(e.uri), Size(cote, cote), null) } catch (_: Exception) { null }

    /** Netteté (variance du laplacien) et empreinte visuelle (pour écarter les doublons). */
    private fun noter(c: Context, p: Photo) {
        val b = miniature(c, p.e, 192) ?: return
        val s = Bitmap.createScaledBitmap(b, 160, (160f * b.height / b.width).toInt().coerceAtLeast(8), true)
        val w = s.width; val h = s.height; val px = IntArray(w * h); s.getPixels(px, 0, w, 0, 0, w, h)
        val g = DoubleArray(w * h) { val v = px[it]; 0.299 * ((v shr 16) and 255) + 0.587 * ((v shr 8) and 255) + 0.114 * (v and 255) }
        var somme = 0.0; var somme2 = 0.0; var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) { val i = y * w + x
            val l = g[i - 1] + g[i + 1] + g[i - w] + g[i + w] - 4 * g[i]; somme += l; somme2 += l * l; n++ }
        p.nettete = if (n > 0) somme2 / n - (somme / n) * (somme / n) else 0.0
        val d = Bitmap.createScaledBitmap(b, 9, 8, true); var hsh = 0L
        for (y in 0 until 8) for (x in 0 until 8) { fun gr(v: Int) = ((v shr 16) and 255) + ((v shr 8) and 255) + (v and 255)
            if (gr(d.getPixel(x, y)) > gr(d.getPixel(x + 1, y))) hsh = hsh or (1L shl (y * 8 + x)) }
        p.empreinte = hsh
    }

    /** Les plus belles photos du jour : les plus nettes, sans doublons, puis remises dans l'ordre de la journée. */
    fun choisir(c: Context, photos: List<Entree>, max: Int = 4): List<Entree> {
        if (photos.isEmpty()) return emptyList()
        val pas = Math.max(1, photos.size / 60)   // au plus ~60 photos examinées par jour, réparties dans la journée
        val cand = photos.filterIndexed { i, _ -> i % pas == 0 }.map { Photo(it) }
        cand.forEach { noter(c, it) }
        val pris = ArrayList<Photo>()
        fun doublon(p: Photo) = pris.any { it === p || java.lang.Long.bitCount(it.empreinte xor p.empreinte) <= 10 }
        // d'abord la plus nette de chaque moment de la journée (matin, midi, après-midi, soir…), puis on complète
        val t0 = cand.first().e.t; val t1 = cand.last().e.t; val tranche = ((t1 - t0) / max).coerceAtLeast(1)
        for (k in 0 until max) cand.filter { ((it.e.t - t0) / tranche).toInt().coerceAtMost(max - 1) == k }
            .sortedByDescending { it.nettete }.firstOrNull { !doublon(it) }?.let { pris.add(it) }
        for (p in cand.sortedByDescending { it.nettete }) { if (pris.size >= max) break; if (!doublon(p)) pris.add(p) }
        return pris.map { it.e }.sortedBy { it.t }
    }

    // ---------- chiffres et étapes ----------
    private fun duree(ms: Long): String { val m = ms / 60_000; return if (m < 60) "$m min" else "%d h %02d".format(m / 60, m % 60) }

    fun chiffres(j: Jour): List<Pair<String, String>> {
        val l = ArrayList<Pair<String, String>>()
        val km = Trace.km(j.pts)
        if (j.pts.size > 1) l.add("Distance" to "%.1f km".format(Locale.FRANCE, km))
        val t0 = listOfNotNull(j.pts.firstOrNull()?.t, j.photos.firstOrNull()?.t).minOrNull()
        val t1 = listOfNotNull(j.pts.lastOrNull()?.t, j.photos.lastOrNull()?.t).maxOrNull()
        if (t0 != null) l.add("Départ" to hf.format(Date(t0)))
        if (t1 != null) l.add("Arrivée" to hf.format(Date(t1)))
        var mouv = 0L
        for (i in 1 until j.pts.size) { val a = j.pts[i - 1]; val b = j.pts[i]; val dt = b.t - a.t
            if (dt in 1..900_000) { val r = FloatArray(1); android.location.Location.distanceBetween(a.lat, a.lon, b.lat, b.lon, r); if (r[0] / (dt / 1000.0) > 0.5) mouv += dt } }
        if (mouv > 0) l.add("En mouvement" to duree(mouv))
        j.pts.mapNotNull { it.ele }.maxOrNull()?.let { l.add("Altitude max" to "%,d m".format(Locale.FRANCE, Math.round(it))) }
        l.add("Photos" to j.photos.size.toString())
        return l
    }

    /** Lieux traversés dans l'ordre, avec l'heure du premier passage. */
    fun etapes(c: Context, j: Jour, max: Int = 12): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        val sources: List<Triple<Long, Double, Double>> = if (j.pts.isNotEmpty()) j.pts.map { Triple(it.t, it.lat, it.lon) }
            else j.photos.filter { it.lat != null }.map { Triple(it.t, it.lat!!, it.lon!!) }
        var dern = -1L
        val brut = ArrayList<Pair<Long, String>>()
        for ((t, la, lo) in sources) {
            if (dern >= 0 && t - dern < 120_000) continue
            dern = t
            val v = try { Lieux.chercher(c, la, lo)?.texte() } catch (_: Exception) { null } ?: continue
            if (brut.isEmpty() || brut.last().second != v) brut.add(t to v)
        }
        // on ignore les lieux à peine effleurés (moins de 15 min, ville voisine qui « clignote ») sauf le départ et l'arrivée
        val fin = sources.lastOrNull()?.first ?: 0L
        for ((i, e) in brut.withIndex()) {
            val suivant = if (i + 1 < brut.size) brut[i + 1].first else fin
            if (i == 0 || i == brut.size - 1 || suivant - e.first >= 15 * 60_000L) { if (out.isEmpty() || out.last().second != e.second) out.add(e) }
        }
        if (out.isEmpty()) j.photos.map { it.lieu.removePrefix("≈ ").trim() }.filter { it.isNotEmpty() }.distinct().forEach { out.add((j.photos.firstOrNull()?.t ?: 0L) to it) }
        if (out.size <= max) return out
        // trop d'étapes : on garde la première, la dernière et des étapes réparties entre les deux
        return (0 until max).map { out[it * (out.size - 1) / (max - 1)] }.distinct()
    }

    // ---------- PDF ----------
    private fun p(size: Float, couleur: Int = NOIR, gras: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = couleur; typeface = if (gras) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
    private fun coupe(t: String, pt: Paint, largeur: Float): String { if (pt.measureText(t) <= largeur) return t
        var s = t; while (s.isNotEmpty() && pt.measureText("$s…") > largeur) s = s.dropLast(1); return "$s…" }
    private fun image(cv: Canvas, b: Bitmap, r: RectF) {   // recadrée pour remplir le cadre
        val k = Math.max(r.width() / b.width, r.height() / b.height)
        val sw = r.width() / k; val sh = r.height() / k
        val src = android.graphics.Rect(((b.width - sw) / 2).toInt(), ((b.height - sh) / 2).toInt(), ((b.width + sw) / 2).toInt(), ((b.height + sh) / 2).toInt())
        cv.drawBitmap(b, src, r, Paint(Paint.FILTER_BITMAP_FLAG))
    }
    private fun piedDePage(cv: Canvas, n: Int) {
        cv.drawText("TRACE PHOTO · roadbook", M.toFloat(), H - 18f, p(8f, GRIS))
        val s = n.toString(); val pp = p(8f, GRIS); cv.drawText(s, W - M - pp.measureText(s), H - 18f, pp)
    }

    /** Crée le PDF dans Documents/TRACE_PHOTO. progres(texte, pourcentage). Retourne l'Uri du PDF. */
    fun creer(c: Context, v: Voyage, progres: (String, Int) -> Unit): Uri? {
        progres("Noms de lieux…", 1); Lieux.assurer(c)   // télécharge la base précise si elle manque
        val doc = PdfDocument(); var num = 0
        val etapesTot = v.jours.size * 2 + 1; var fait = 0
        fun avance(t: String) { fait++; progres(t, fait * 100 / etapesTot) }
        val jfr = SimpleDateFormat("EEEE d MMMM yyyy", Locale.FRANCE)

        // couverture
        progres("Carte du voyage…", 2)
        run {
            val pg = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++num).create()); val cv = pg.canvas
            cv.drawRect(0f, 0f, W.toFloat(), 150f, Paint().apply { color = NOIR })
            cv.drawText("ROADBOOK", M.toFloat(), 78f, p(40f, Color.WHITE, true))
            cv.drawText(periode(v).replaceFirstChar { it.uppercase() }, M.toFloat(), 112f, p(17f, 0xFFCFD8DC.toInt()))
            val tous = v.jours.flatMap { it.pts }
            val pos = v.jours.flatMap { it.photos }.filter { it.lat != null }.map { it.lat!! to it.lon!! }
            val r = RectF(M.toFloat(), 175f, (W - M).toFloat(), 610f)
            image(cv, carte(c, (r.width() * 1.5f).toInt(), (r.height() * 1.5f).toInt(), tous, emptyList(), if (pos.size > 400) pos.filterIndexed { i, _ -> i % (pos.size / 400 + 1) == 0 } else pos), r)
            cv.drawRect(r, Paint().apply { style = Paint.Style.STROKE; color = 0xFFB0BEC5.toInt(); strokeWidth = 1f })
            val chiffres = listOf("%d".format(v.jours.size) to (if (v.jours.size > 1) "jours" else "jour"),
                "%.0f".format(Locale.FRANCE, v.km) to "km", "%d".format(v.nbPhotos) to "photos")
            val cw = (W - 2 * M) / 3f
            for ((i, ch) in chiffres.withIndex()) {
                val x = M + i * cw
                cv.drawText(ch.first, x, 680f, p(38f, ROUGE, true)); cv.drawText(ch.second, x, 704f, p(14f, GRIS))
            }
            val lieux = v.jours.flatMap { it.photos }.map { it.lieu.removePrefix("≈ ").trim() }.filter { it.isNotEmpty() }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(4).map { it.key.substringBefore(",") }
            if (lieux.isNotEmpty()) cv.drawText(coupe(lieux.joinToString(" · "), p(14f), (W - 2 * M).toFloat()), M.toFloat(), 745f, p(14f, NOIR))
            cv.drawText("Fond de carte © les contributeurs d'OpenStreetMap", M.toFloat(), H - 34f, p(8f, GRIS))
            piedDePage(cv, num); doc.finishPage(pg)
        }

        for ((k, j) in v.jours.withIndex()) {
            avance("Jour ${k + 1} / ${v.jours.size} : choix des photos…")
            val belles = choisir(c, j.photos)
            avance("Jour ${k + 1} / ${v.jours.size} : carte…")
            // page du jour : carte, chiffres, étapes
            val pg = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++num).create()); val cv = pg.canvas
            cv.drawRect(0f, 0f, W.toFloat(), 70f, Paint().apply { color = ROUGE })
            cv.drawText("JOUR ${k + 1}", M.toFloat(), 32f, p(13f, 0xFFFFCDD2.toInt(), true))
            cv.drawText(jfr.format(jf.parse(j.cle)!!).replaceFirstChar { it.uppercase() }, M.toFloat(), 56f, p(20f, Color.WHITE, true))
            val r = RectF(M.toFloat(), 88f, (W - M).toFloat(), 410f)
            val num_ = belles.filter { it.lat != null }.map { it.lat!! to it.lon!! }
            val autres = j.photos.filter { it.lat != null }.map { it.lat!! to it.lon!! }
            image(cv, carte(c, (r.width() * 1.3f).toInt(), (r.height() * 1.3f).toInt(), j.pts, num_, autres), r)
            cv.drawRect(r, Paint().apply { style = Paint.Style.STROKE; color = 0xFFB0BEC5.toInt(); strokeWidth = 1f })
            // chiffres du jour (cases)
            val ch = chiffres(j); val cw = (W - 2 * M) / ch.size.coerceAtLeast(1).toFloat()
            for ((i, x) in ch.withIndex()) {
                val bx = M + i * cw
                cv.drawText(coupe(x.second, p(15f, NOIR, true), cw - 6), bx, 446f, p(15f, NOIR, true))
                cv.drawText(x.first, bx, 462f, p(9f, GRIS))
            }
            cv.drawLine(M.toFloat(), 478f, (W - M).toFloat(), 478f, Paint().apply { color = 0xFFCFD8DC.toInt() })
            // étapes
            cv.drawText("Étapes", M.toFloat(), 504f, p(14f, BLEU, true))
            var y = 528f
            val et = etapes(c, j)
            if (et.isEmpty()) cv.drawText("Pas de position ce jour-là.", M.toFloat(), y, p(11f, GRIS))
            for ((t, lieu) in et) { if (y > H - 60) break
                cv.drawText(hf.format(Date(t)), M.toFloat(), y, p(11f, GRIS, true))
                cv.drawText(coupe(lieu, p(11f), (W - 2 * M - 50).toFloat()), M + 50f, y, p(11f)); y += 19f }
            piedDePage(cv, num); doc.finishPage(pg)

            // page des photos
            if (belles.isNotEmpty()) {
                val pg2 = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++num).create()); val c2 = pg2.canvas
                c2.drawText("JOUR ${k + 1} · LES PHOTOS", M.toFloat(), 58f, p(13f, ROUGE, true))
                val gap = 14f; val cw2 = (W - 2 * M - gap) / 2f; val chh = (H - 110f - 60f - gap) / 2f
                for ((i, e) in belles.withIndex()) {
                    val x = M + (i % 2) * (cw2 + gap); val yy = 80f + (i / 2) * (chh + gap)
                    val ri = RectF(x, yy, x + cw2, yy + chh - 34f)
                    val b = miniature(c, e, 1024)
                    if (b != null) image(c2, b, ri) else c2.drawRect(ri, Paint().apply { color = 0xFFECEFF1.toInt() })
                    val pc = Paint(Paint.ANTI_ALIAS_FLAG)
                    if (e.lat != null) { pc.color = NOIR; c2.drawCircle(x + 16f, yy + 16f, 11f, pc); c2.drawText((num_.indexOf(e.lat to e.lon) + 1).toString(), x + 16f, yy + 20.5f, p(12f, Color.WHITE, true).apply { textAlign = Paint.Align.CENTER }) }
                    c2.drawText(hf.format(Date(e.t)), x, yy + chh - 18f, p(11f, NOIR, true))
                    c2.drawText(coupe(e.lieu.ifEmpty { "Lieu inconnu" }, p(10f, GRIS), cw2 - 40f), x + 40f, yy + chh - 18f, p(10f, GRIS))
                }
                piedDePage(c2, num); doc.finishPage(pg2)
            }
        }
        progres("Enregistrement du PDF…", 99)
        val a = v.jours.first().cle; val b = v.jours.last().cle
        val nom = if (a == b) "ROADBOOK_$a.pdf" else "ROADBOOK_${a}_au_$b.pdf"
        val cr = c.contentResolver
        return try {
            try { cr.delete(MediaStore.Files.getContentUri("external"), "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf(nom, "Documents/TRACE_PHOTO/")) } catch (_: Exception) {}
            val cv = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, nom); put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf"); put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/TRACE_PHOTO") }
            val u = cr.insert(MediaStore.Files.getContentUri("external"), cv) ?: return null
            cr.openOutputStream(u)?.use { doc.writeTo(it) }
            u
        } finally { doc.close() }
    }
}
