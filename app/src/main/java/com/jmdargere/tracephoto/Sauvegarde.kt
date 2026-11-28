package com.jmdargere.tracephoto

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Sauvegarde automatique : les traces, le carnet, les repères et les réglages sont rangés dans un seul fichier
 * Documents/TRACE_PHOTO/TRACE_PHOTO_sauvegarde.zip (remplacé à chaque fois). Après une réinstallation, « Restaurer »
 * remet tout en place sans rien effacer de ce qui existe déjà (seuls les réglages reprennent les valeurs sauvegardées).
 */
object Sauvegarde {
    const val NOM = "TRACE_PHOTO_sauvegarde.zip"
    private val fichiersSimples = listOf("importes.tsv", "marques.tsv", "tz.tsv", "evenements.log")
    private val clesReglages = listOf("fuseau", "decal", "sans", "sup", "lieu", "ren", "auto", "coord", "vois", "eco", "lisse", "tel", "parapp", "album",
        "prog_d", "prog_f", "prog", "rappel", "oubli", "j_jours_trace", "j_trace")

    private fun prefs(c: Context) = c.getSharedPreferences("trace", Context.MODE_PRIVATE)

    /** Écrit la sauvegarde. Retourne le nombre de traces sauvegardées, ou -1 en cas d'échec. */
    @Synchronized fun faire(c: Context): Int {
        // rien à sauvegarder (ex. juste après une réinstallation) : on ne crée pas de sauvegarde vide
        val traces = Trace.dir(c).listFiles { x -> x.name.endsWith(".gpx") }?.size ?: 0
        if (traces == 0 && !File(c.filesDir, "importes.tsv").exists() && !File(c.filesDir, "marques.tsv").exists()) return 0
        return try {
            val tmp = File(c.cacheDir, NOM)
            var n = 0
            ZipOutputStream(tmp.outputStream()).use { z ->
                Trace.dir(c).listFiles { x -> x.name.endsWith(".gpx") }?.forEach { f ->
                    z.putNextEntry(ZipEntry("traces/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry(); n++ }
                for (nom in fichiersSimples) { val f = File(c.filesDir, nom); if (f.exists()) { z.putNextEntry(ZipEntry(nom)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() } }
                val sp = prefs(c); val sb = StringBuilder()
                for (k in clesReglages) { val v = sp.all[k] ?: continue
                    val type = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; else -> "s" }
                    sb.append(k).append('\t').append(type).append('\t').append(v.toString().replace("\n", " ")).append('\n') }
                z.putNextEntry(ZipEntry("reglages.tsv")); z.write(sb.toString().toByteArray()); z.closeEntry()
            }
            val cr = c.contentResolver; val sp = prefs(c)
            // réécrit le même fichier si possible (un seul fichier de sauvegarde, pas de doublons)
            var u: Uri? = sp.getString("sauv_uri", null)?.let { Uri.parse(it) }
            val ecrit = u != null && try { cr.openOutputStream(u!!, "wt")?.use { o -> tmp.inputStream().use { it.copyTo(o) } } != null } catch (_: Exception) { false }
            if (!ecrit) {
                val v = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, NOM); put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/TRACE_PHOTO") }
                u = cr.insert(MediaStore.Files.getContentUri("external"), v) ?: return -1
                cr.openOutputStream(u!!)?.use { o -> tmp.inputStream().use { it.copyTo(o) } }
                sp.edit().putString("sauv_uri", u.toString()).apply()
            }
            tmp.delete()
            sp.edit().putLong("sauv_t", System.currentTimeMillis()).apply()
            n
        } catch (_: Exception) { -1 }
    }

    /** En arrière-plan, si la dernière sauvegarde date de plus de 12 h. */
    fun siBesoin(c: Context) {
        if (System.currentTimeMillis() - prefs(c).getLong("sauv_t", 0) < 12 * 3600_000L) return
        Thread { faire(c) }.start()
    }

    /** Remet en place une sauvegarde choisie par l'utilisateur. Rien n'est effacé : les lignes et traces déjà présentes sont gardées. Retourne le nombre de traces ajoutées. */
    @Synchronized fun restaurer(c: Context, u: Uri): Int {
        var traces = 0
        ZipInputStream(c.contentResolver.openInputStream(u) ?: throw IllegalStateException("fichier illisible")).use { z ->
            var e = z.nextEntry; var vu = false
            while (e != null) {
                val nom = e.name
                when {
                    nom.startsWith("traces/") && nom.endsWith(".gpx") && !nom.contains("..") -> { vu = true
                        val f = File(Trace.dir(c), nom.removePrefix("traces/"))
                        if (!f.exists()) { f.outputStream().use { z.copyTo(it) }; traces++ } }
                    nom in fichiersSimples -> { vu = true
                        val f = File(c.filesDir, nom)
                        val deja = if (f.exists()) f.readLines().toHashSet() else HashSet()
                        val nouvelles = z.readBytes().toString(Charsets.UTF_8).lines().filter { it.isNotBlank() && it !in deja }
                        if (nouvelles.isNotEmpty()) f.appendText(nouvelles.joinToString("\n") + "\n") }
                    nom == "reglages.tsv" -> { vu = true
                        val sp = prefs(c); val ed = sp.edit()
                        z.readBytes().toString(Charsets.UTF_8).lines().forEach { l -> val p = l.split('\t')
                            if (p.size == 3 && p[0] in clesReglages) when (p[1]) {
                                "b" -> ed.putBoolean(p[0], p[2] == "true"); "i" -> p[2].toIntOrNull()?.let { ed.putInt(p[0], it) }
                                "l" -> p[2].toLongOrNull()?.let { ed.putLong(p[0], it) }; else -> ed.putString(p[0], p[2]) } }
                        ed.apply() }
                }
                e = z.nextEntry
            }
            if (!vu) throw IllegalStateException("ce n'est pas une sauvegarde TRACE PHOTO")
        }
        return traces
    }
}
