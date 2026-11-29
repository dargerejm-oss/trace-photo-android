package com.jmdargere.tracephoto

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import java.util.TimeZone

class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var etat: TextView
    private lateinit var btnTrace: Button
    private lateinit var btnGeo: Button
    private lateinit var carte: TextView
    private lateinit var barre: ProgressBar
    private lateinit var banniere: TextView
    private lateinit var bilanTxt: TextView
    private lateinit var etFuseau: EditText
    private lateinit var etDecal: EditText
    private lateinit var cbSans: CheckBox
    private lateinit var cbVois: CheckBox
    private lateinit var cbRappel: CheckBox
    private lateinit var cbProg: CheckBox
    private lateinit var etPd: EditText
    private lateinit var etPf: EditText
    private lateinit var sablier: android.widget.FrameLayout
    private var sablierWeb: android.webkit.WebView? = null
    private lateinit var cbEco: CheckBox
    private lateinit var cbLisse: CheckBox
    private lateinit var cbTel: CheckBox
    private lateinit var cbParApp: CheckBox
    private lateinit var etAlbum: EditText
    private val RC_CALIB = 4
    private lateinit var cbSup: CheckBox
    private var dernierGeo: Geoloc? = null
    private var dernierBilan: Bilan? = null
    private val RC_AUTH = 3
    private lateinit var cbLieu: CheckBox
    private lateinit var cbRen: CheckBox
    private lateinit var cbAuto: CheckBox
    private lateinit var cbCoord: CheckBox
    private lateinit var btnDossier: Button
    private lateinit var btnCarteVue: Button
    private var dernierArbre: Uri? = null
    private var dernierVisu: Uri? = null
    private lateinit var btnStop: Button
    private var travail: Geoloc? = null
    private var enCours = false
    private val RC_LOC = 1; private val RC_DOSSIER = 2; private val RC_TEL = 7
    private val sp by lazy { getSharedPreferences("trace", MODE_PRIVATE) }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun fond(c: Int, r: Int = 18) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    private fun gros(txt: String, c: Int): Button = Button(this).apply {
        text = txt; setTextColor(Color.WHITE); textSize = 19f; typeface = Typeface.DEFAULT_BOLD; background = fond(c); isAllCaps = false
        layoutParams = LinearLayout.LayoutParams(-1, dp(86)).apply { topMargin = dp(10) }
    }
    private fun txt(t: String, sz: Float = 15f, c: Int = Color.parseColor("#263238")) = TextView(this).apply { text = t; textSize = sz; setTextColor(c) }

    private lateinit var majBandeau: TextView
    private lateinit var avert: TextView
    private lateinit var restoBtn: Button
    private lateinit var resteTxt: TextView
    private lateinit var btnSansPos: Button
    private lateinit var cbOubli: CheckBox
    private var eta: Eta? = null
    private var sansSauve = false
    private val RC_RESTO = 8
    private var kmCache = 0.0; private var kmQuand = 0L

    private fun carteBloc() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = fond(Color.WHITE, 22); setPadding(dp(14), dp(14), dp(14), dp(14)) }
    private fun lpBloc() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
    private fun petit(t: String, c: String, a: () -> Unit) = Button(this).apply { text = t; isAllCaps = false; textSize = 16f; setTextColor(Color.WHITE); gravity = Gravity.CENTER_VERTICAL or Gravity.START
        setPadding(dp(16), dp(10), dp(12), dp(10)); minHeight = dp(56); background = fond(Color.parseColor(c), 14); setOnClickListener { a() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) } }
    /** Titre repliable : touche pour ouvrir / fermer la boîte. */
    private fun pli(titre: String, box: LinearLayout): TextView = txt("▸  $titre", 19f, Color.parseColor("#1565C0")).apply {
        typeface = Typeface.DEFAULT_BOLD; setPadding(dp(16), dp(16), dp(16), dp(16)); background = fond(Color.WHITE, 18)
        setOnClickListener { val ouvert = box.visibility != View.VISIBLE; box.visibility = if (ouvert) View.VISIBLE else View.GONE; text = (if (ouvert) "▾  " else "▸  ") + titre } }

    /** Essai de 30 jours termine : seul l'ecran « version complete » est construit, le reste de l'appli ne tourne pas. */
    private var essaiFini = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e -> try { java.io.File(filesDir, "crash.txt").writeText(android.util.Log.getStackTraceString(e)) } catch (_: Exception) {}; prev?.uncaughtException(th, e) }
        val sv = ScrollView(this); sv.setBackgroundColor(Color.parseColor("#ECEFF1"))
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(30), dp(16), dp(30)) }
        sv.addView(root); setContentView(sv)

        root.addView(txt("📍 TRACE PHOTO", 28f, Color.parseColor("#C62828")).apply { typeface = Typeface.DEFAULT_BOLD })
        root.addView(txt(T.t("sub"), 15f, Color.parseColor("#455A64")))
        // version d'essai : une ligne fine ; terminee : un seul ecran pour obtenir la version complete
        if (Essai.actif) {
            val jours = Essai.joursRestants(this)
            val v = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
            if (jours == 0) {
                root.addView(txt(T.t("essai_fin"), 18f).apply { setPadding(dp(4), dp(30), dp(4), dp(20)) })
                root.addView(gros(T.t("essai_btn"), Color.parseColor("#2E7D32")).apply { setOnClickListener { souci(v) } }, lpBloc())
                root.addView(txt("+33 6 13 37 10 42 · dargerejm@gmail.com", 13f, Color.parseColor("#546E7A")).apply { setPadding(dp(4), dp(14), 0, 0) })
                essaiFini = true
                return
            }
            root.addView(txt(T.f("essai_jours", jours), 15f, Color.parseColor(if (jours <= 5) "#C62828" else "#6A1B9A")).apply {
                typeface = Typeface.DEFAULT_BOLD; setPadding(dp(4), dp(8), dp(4), dp(4)); setOnClickListener { souci(v) } })
        }

        // bandeau de mise à jour (caché tant qu'il n'y a rien de nouveau)
        majBandeau = txt("", 17f, Color.WHITE).apply { typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(dp(14), dp(14), dp(14), dp(14))
            background = fond(Color.parseColor("#EF6C00")); visibility = View.GONE; setOnClickListener { installerMaj() } }
        root.addView(majBandeau, lpBloc())
        restoBtn = petit(T.t("resto_accueil"), "#6A1B9A") { restaurer() }.apply { visibility = View.GONE; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }; setPadding(dp(16), dp(14), dp(12), dp(14)) }
        root.addView(restoBtn)

        // ---- bloc 1 : la trace ----
        val b1 = carteBloc(); root.addView(b1, lpBloc())
        etat = txt("", 16f).apply { setPadding(dp(4), 0, dp(4), dp(4)) }
        b1.addView(etat)
        btnTrace = gros(T.t("go"), Color.parseColor("#2E7D32")).also { it.textSize = 27f; it.layoutParams = LinearLayout.LayoutParams(-1, dp(150)).apply { topMargin = dp(10) }; it.setOnClickListener { basculeTrace() } }
        b1.addView(btnTrace)
        avert = txt("", 14f, Color.parseColor("#E65100")).apply { setPadding(dp(12), dp(10), dp(12), dp(10)); background = fond(Color.parseColor("#FFF3E0"), 12); visibility = View.GONE }
        b1.addView(avert, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        // ---- bloc 2 : importer les photos ----
        val b2 = carteBloc(); root.addView(b2, lpBloc())
        carte = txt("", 14f).apply { setPadding(dp(4), 0, dp(4), 0) }
        b2.addView(carte)
        btnGeo = gros(T.t("geo"), Color.parseColor("#1565C0")).also { it.textSize = 21f; it.layoutParams = LinearLayout.LayoutParams(-1, dp(100)).apply { topMargin = dp(10) }; it.setOnClickListener { lancer(false) } }
        b2.addView(btnGeo)
        barre = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { visibility = View.GONE; max = 100 }
        b2.addView(barre, LinearLayout.LayoutParams(-1, dp(26)).apply { topMargin = dp(10) })
        resteTxt = txt("", 17f, Color.parseColor("#1565C0")).apply { typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; visibility = View.GONE }
        b2.addView(resteTxt)
        sablier = android.widget.FrameLayout(this).apply { visibility = View.GONE }  // le sablier animé est chargé au premier import (ouverture plus rapide)
        b2.addView(sablier, LinearLayout.LayoutParams(-1, dp(250)))
        btnStop = Button(this).apply { text = T.t("stop_trt"); setTextColor(Color.WHITE); background = fond(Color.parseColor("#B71C1C")); visibility = View.GONE
            setOnClickListener { travail?.annule = true } }
        b2.addView(btnStop, LinearLayout.LayoutParams(-1, dp(56)))
        banniere = txt("", 26f, Color.WHITE).apply { gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD; visibility = View.GONE; setPadding(0, dp(18), 0, dp(18)) }
        b2.addView(banniere, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        bilanTxt = txt("", 16f).apply { setPadding(dp(14), dp(10), dp(14), dp(10)); background = fond(Color.parseColor("#F5F7F8")); visibility = View.GONE }
        b2.addView(bilanTxt, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        btnSansPos = petit("", "#EF6C00") { voirSansPos() }.apply { visibility = View.GONE }
        b2.addView(btnSansPos)
        btnCarteVue = petit(T.t("b_carte"), "#00838F") { ouvrirCarte() }.apply { visibility = View.GONE }
        b2.addView(btnCarteVue)

        // ---- bloc 3 : le reste, replié ----
        val outils = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(0, 0, 0, dp(6)) }
        root.addView(pli(T.t("outils"), outils), lpBloc()); root.addView(outils)
        outils.addView(petit("📔  Créer mon roadbook (PDF du voyage)", "#AD1457") { roadbook() })
        outils.addView(petit(T.t("b_marque"), "#F9A825") { marquerIci() })
        btnDossier = petit(T.t("b_visio"), "#6A1B9A") { startActivity(Intent(this@MainActivity, ViewerActivity::class.java)) }
        outils.addView(btnDossier)
        outils.addView(petit(T.t("b_journal"), "#EF6C00") { startActivity(Intent(this@MainActivity, JournalActivity::class.java)) })
        outils.addView(petit(T.t("b_gpx"), "#00838F") { exporterGpx() })
        outils.addView(petit(T.t("autre"), "#1565C0") { lancer(true) })
        outils.addView(petit(T.t("b_nettoie"), "#B71C1C") { nettoyerCarte() })
        outils.addView(petit(T.t("b_sauv"), "#455A64") { sauvegarderMaintenant() })
        outils.addView(petit(T.t("b_resto"), "#455A64") { restaurer() })
        outils.addView(petit(T.t("b_histo"), "#455A64") { montrerHisto() })
        outils.addView(petit("🧹 Remise à zéro (choisir ce qu'on efface)", "#455A64") { remiseAZero() })

        val reg = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; background = fond(Color.WHITE, 18); setPadding(dp(14), dp(8), dp(14), dp(14)) }
        root.addView(pli(T.t("reglages_t"), reg), lpBloc()); root.addView(reg, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        fun titreR(t: String) = txt(t, 16f, Color.parseColor("#1565C0")).apply { typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(16), 0, dp(2)) }
        reg.addView(titreR("🕐 Heure de l'appareil photo"))
        reg.addView(txt(T.t("fuseau"), 13f))
        etFuseau = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText(sp.getString("fuseau", "")) }
        reg.addView(etFuseau)
        reg.addView(txt(T.t("decal"), 13f))
        etDecal = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED; setText(sp.getString("decal", "")) }
        reg.addView(etDecal)
        reg.addView(Button(this).apply { text = T.t("calib"); isAllCaps = false; setOnClickListener { calibrer() } })
        reg.addView(titreR("📷 Import des photos"))
        reg.addView(txt(T.t("album"), 13f))
        etAlbum = EditText(this).apply { setText(sp.getString("album", "Fuji X-E4").let { if (it == "Fuji " + "X4") "Fuji X-E4" else it }); setSingleLine() }; reg.addView(etAlbum)
        cbParApp = CheckBox(this).apply { text = T.t("o_parapp"); isChecked = sp.getBoolean("parapp", false) }; reg.addView(cbParApp)
        cbSans = CheckBox(this).apply { text = T.t("o_sans"); isChecked = sp.getBoolean("sans", true) }; reg.addView(cbSans)
        cbVois = CheckBox(this).apply { text = T.t("o_vois"); isChecked = sp.getBoolean("vois", true) }; reg.addView(cbVois)
        cbLieu = CheckBox(this).apply { text = T.t("o_lieu"); isChecked = sp.getBoolean("lieu", true) }; reg.addView(cbLieu)
        cbRen = CheckBox(this).apply { text = T.t("o_ren"); isChecked = sp.getBoolean("ren", true) }; reg.addView(cbRen)
        cbCoord = CheckBox(this).apply { text = T.t("o_coord"); isChecked = sp.getBoolean("coord", true) }; reg.addView(cbCoord)
        cbSup = CheckBox(this).apply { text = T.t("o_sup"); isChecked = sp.getBoolean("sup", true) }; reg.addView(cbSup)
        cbAuto = CheckBox(this).apply { text = T.t("o_auto"); isChecked = sp.getBoolean("auto", false) }; reg.addView(cbAuto)
        cbTel = CheckBox(this).apply { text = "📱 Ajouter aussi les photos prises avec la caméra du téléphone (pas les captures d'écran ni les téléchargements)"; isChecked = sp.getBoolean("tel", false) && Telephone.ok(this@MainActivity)
            setOnCheckedChangeListener { _, v -> sp.edit().putBoolean("tel", v).apply(); if (v) { if (Telephone.ok(this@MainActivity)) syncTel(true) else requestPermissions(Telephone.permissions(), RC_TEL) } } }
        reg.addView(cbTel)
        reg.addView(titreR("🥾 Trace"))
        cbEco = CheckBox(this).apply { text = T.t("o_eco"); isChecked = sp.getBoolean("eco", true) }; reg.addView(cbEco)
        cbLisse = CheckBox(this).apply { text = "〰 Lisser la trace (ignorer le bruit et les sauts du GPS)"; isChecked = sp.getBoolean("lisse", true) }; reg.addView(cbLisse)
        cbOubli = CheckBox(this).apply { text = T.t("o_oubli"); isChecked = sp.getBoolean("oubli", true)
            setOnCheckedChangeListener { _, on -> sp.edit().putBoolean("oubli", on).apply(); Oubli.armer(this@MainActivity); if (on && !Oubli.toujoursAutorise(this@MainActivity)) demanderToujours(true) } }; reg.addView(cbOubli)
        cbRappel = CheckBox(this).apply { text = T.t("o_rappel"); isChecked = sp.getBoolean("rappel", false)
            setOnCheckedChangeListener { _, on -> sp.edit().putBoolean("rappel", on).apply(); Rappel.armer(this@MainActivity, on) } }; reg.addView(cbRappel)
        cbProg = CheckBox(this).apply { text = T.t("o_prog"); isChecked = sp.getBoolean("prog", false)
            setOnCheckedChangeListener { _, on -> sp.edit().putBoolean("prog", on).apply(); if (on) { demanderToujours(); if (Programme.dedans(this@MainActivity) && !TraceService.actif) basculeTrace() }; Programme.armer(this@MainActivity) } }; reg.addView(cbProg)
        val lp = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        etPd = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText(sp.getInt("prog_d", 8).toString()); setSingleLine(); gravity = Gravity.CENTER }
        etPf = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText(sp.getInt("prog_f", 20).toString()); setSingleLine(); gravity = Gravity.CENTER }
        lp.addView(txt(T.t("prog_de"), 14f)); lp.addView(etPd, LinearLayout.LayoutParams(dp(70), -2)); lp.addView(txt(T.t("prog_a"), 14f)); lp.addView(etPf, LinearLayout.LayoutParams(dp(70), -2)); lp.addView(txt(" h", 14f))
        reg.addView(lp)
        reg.addView(titreR("🔧 Si la trace s'arrête toute seule"))
        reg.addView(Button(this).apply { text = T.t("b_toujours"); isAllCaps = false; setOnClickListener { demanderToujours(true) } })
        reg.addView(Button(this).apply { text = T.t("batt"); isAllCaps = false; setOnClickListener { reglerBatterie() } })
        reg.addView(txt(T.t("garde2"), 12f, Color.parseColor("#546E7A")).apply { setPadding(0, dp(12), 0, 0) })

        val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
        // 4.2.2 : un souci ? message deja rempli (appli, version, telephone)
        root.addView(Button(this).apply { text = T.t("souci"); isAllCaps = false; setOnClickListener { souci(version ?: "") } })
        root.addView(txt("Version $version · " + T.t("versiontxt") + "\nInstagram @jean_michel_dargere\n📞 +33 6 13 37 10 42 · ✉ dargerejm@gmail.com\n" + T.t("credit"), 12f, Color.parseColor("#546E7A")).apply { setPadding(dp(4), dp(18), 0, 0) })
        Oubli.armer(this)
        onNewIntent(intent)
    }

    /** Message deja rempli pour l'auteur : WhatsApp ou mail. Rien ne part tout seul. */
    private fun souci(version: String) {
        val fiche = "Trace Photo $version" + System.lineSeparator() +
            "Téléphone : ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}" +
            System.lineSeparator() + System.lineSeparator() + "Mon souci : "
        fun ouvrir(i: Intent) { try { startActivity(i) } catch (_: Exception) { Toast.makeText(this, "dargerejm@gmail.com · +33 6 13 37 10 42", Toast.LENGTH_LONG).show() } }
        android.app.AlertDialog.Builder(this).setTitle(T.t("souci")).setMessage(T.t("souci_msg"))
            .setPositiveButton("WhatsApp") { _, _ -> ouvrir(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/33613371042?text=" + Uri.encode(fiche)))) }
            .setNegativeButton("E-mail") { _, _ -> ouvrir(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:dargerejm@gmail.com")).putExtra(Intent.EXTRA_SUBJECT, "Trace Photo").putExtra(Intent.EXTRA_TEXT, fiche)) }
            .setNeutralButton("✕", null).show()
    }

    /** Temps restant « intelligent » : suit la vitesse récente, continue de baisser entre deux mises à jour, lissé et arrondi. */
    private class Eta {
        val debut = System.currentTimeMillis()
        private val mes = ArrayDeque<Pair<Long, Double>>()
        private var lisse = -1.0
        fun maj(pct: Double) {
            val t = System.currentTimeMillis()
            if (mes.isNotEmpty() && pct < mes.last().second) { mes.clear(); lisse = -1.0 }
            mes.addLast(t to pct)
            while (mes.size > 2 && t - mes.first().first > 30_000) mes.removeFirst()
        }
        /** Millisecondes restantes (arrondies), ou -1 si pas encore assez d'informations. */
        fun reste(): Long {
            val now = System.currentTimeMillis()
            val (tDer, pDer) = mes.lastOrNull() ?: return -1
            if (now - debut < 4000 || pDer < 2 || pDer >= 100) { lisse = -1.0; return -1 }
            val global = pDer / (tDer - debut).coerceAtLeast(1)
            val (t0, p0) = mes.first()
            val recent = if (tDer - t0 >= 3000 && pDer > p0) (pDer - p0) / (tDer - t0) else global
            val v = 0.65 * recent + 0.35 * global
            if (v <= 0) return -1
            val brut = ((100 - pDer) / v - (now - tDer)).coerceAtLeast(0.0)
            lisse = if (lisse < 0) brut else (lisse - 500).coerceAtLeast(0.0) * 0.85 + brut * 0.15
            val r = lisse.toLong()
            return if (r < 120_000) ((r + 9_999) / 10_000) * 10_000 else ((r + 30_000) / 60_000) * 60_000
        }
    }
    private fun duree(ms: Long): String { val s = ms / 1000
        return when { s < 60 -> "$s s"; s < 3600 -> "${s / 60} min"; else -> "%d h %02d".format(s / 3600, (s % 3600) / 60) } }
    private val tickEta = object : Runnable { override fun run() {
        val e = eta ?: return
        val r = e.reste()
        resteTxt.text = if (r < 0) T.t("reste_calc") else T.f("reste", duree(r))
        h.postDelayed(this, 500) } }


    private var calibDlg: android.app.AlertDialog? = null
    private fun calibrer() {
        val tv = TextView(this).apply { textSize = 44f; gravity = Gravity.CENTER; typeface = Typeface.MONOSPACE; setPadding(0, dp(24), 0, dp(24)) }
        val fm = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT)
        val run = object : Runnable { override fun run() { tv.text = fm.format(java.util.Date()); h.postDelayed(this, 100) } }
        h.post(run)
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), 0)
            addView(TextView(this@MainActivity).apply { text = T.t("calib_1") }); addView(tv) }
        calibDlg = android.app.AlertDialog.Builder(this).setTitle(T.t("calib")).setView(lay)
            .setPositiveButton(T.t("calib_suite")) { _, _ -> h.removeCallbacks(run)
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/jpeg" }
                startActivityForResult(i, RC_CALIB) }
            .setNegativeButton("✕") { _, _ -> h.removeCallbacks(run) }.setOnCancelListener { h.removeCallbacks(run) }.show()
    }

    private fun calibPhoto(u: Uri) {
        val naif: java.time.LocalDateTime? = try {
            contentResolver.openFileDescriptor(u, "r")!!.use { p ->
                val x = androidx.exifinterface.media.ExifInterface(p.fileDescriptor)
                val s = x.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL) ?: x.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME)
                s?.let { java.time.LocalDateTime.parse(it.trim(), java.time.format.DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")) }
            }
        } catch (_: Exception) { null }
        if (naif == null) { Toast.makeText(this, T.t("calib_err"), Toast.LENGTH_LONG).show(); return }
        val img = ImageView(this).apply { adjustViewBounds = true; setImageURI(u) }
        val et = EditText(this).apply { hint = "HH:MM:SS"; inputType = InputType.TYPE_CLASS_DATETIME; setSingleLine() }
        val hms = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
        val apercu = TextView(this).apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(8), 0, 0) }
        // lit "14:32:05", "14 32 05", "143205" ou "14:32" (secondes = 0)
        fun lire(sx: String): java.time.LocalTime? {
            val n = Regex("\\d+").findAll(sx).map { it.value }.toList()
            val v = if (n.size == 1 && n[0].length == 6) listOf(n[0].substring(0, 2), n[0].substring(2, 4), n[0].substring(4, 6)) else n
            if (v.size < 2) return null
            return try { java.time.LocalTime.of(v[0].toInt(), v[1].toInt(), if (v.size > 2) v[2].toInt() else 0) } catch (_: Exception) { null }
        }
        fun ecart(sx: String): Long? {
            val saisi = lire(sx) ?: return null
            var d = java.time.Duration.between(saisi, naif.toLocalTime()).seconds
            if (d > 43200) d -= 86400; if (d < -43200) d += 86400
            return d
        }
        et.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun afterTextChanged(x: android.text.Editable?) {
                val d = ecart(x.toString())
                apercu.text = if (d == null) "" else "Écart calculé : %d s (%d min %02d s)".format(d, Math.abs(d) / 60, Math.abs(d) % 60)
            }
        })
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), 0)
            addView(img, LinearLayout.LayoutParams(-1, dp(220)))
            addView(TextView(this@MainActivity).apply { text = T.f("calib_2", naif.toLocalTime().format(hms)); textSize = 16f })
            addView(et); addView(apercu) }
        android.app.AlertDialog.Builder(this).setTitle(T.t("calib")).setView(lay)
            .setPositiveButton("OK") { _, _ ->
                val d = ecart(et.text.toString())
                if (d == null) { Toast.makeText(this, T.t("calib_err"), Toast.LENGTH_LONG).show() }
                else { etDecal.setText(d.toString()); sauveReglages(); Toast.makeText(this, T.f("calib_ok", d), Toast.LENGTH_LONG).show() } }
            .setNegativeButton("✕", null).show()
    }

    /** Remise à zéro : l'utilisateur coche ce qu'il veut effacer. Les réglages, les photos de la galerie et la calibration ne sont jamais touchés. */
    private fun remiseAZero() {
        if (TraceService.actif) { Toast.makeText(this, "Arrête d'abord la trace en cours.", Toast.LENGTH_LONG).show(); return }
        val nbTraces = Trace.dir(this).listFiles { x -> x.name.endsWith(".gpx") }?.size ?: 0
        val noms = arrayOf("🥾 Les traces GPS ($nbTraces)", "📔 Le carnet : liste des photos importées", "📍 Les repères « Marquer ici »", "📋 L'historique de la trace", "🗺 Les anciennes cartes (Documents/TRACE_PHOTO)")
        val cases = noms.map { n -> CheckBox(this).apply { text = n; textSize = 16f; isChecked = false } }
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), 0)
            addView(TextView(this@MainActivity).apply { text = "Coche ce que tu veux effacer. Tes photos de la galerie et tes réglages (horloge, album, trace programmée) ne sont pas touchés."; textSize = 14f })
            cases.forEach { addView(it) } }
        android.app.AlertDialog.Builder(this).setTitle("🧹 Remise à zéro").setView(lay)
            .setPositiveButton("EFFACER") { _, _ ->
                val c = cases.map { it.isChecked }
                if (c.none { it }) { Toast.makeText(this, "Rien n'est coché.", Toast.LENGTH_SHORT).show(); return@setPositiveButton }
                if (c[0]) Trace.dir(this).listFiles { x -> x.name.endsWith(".gpx") }?.forEach { it.delete() }
                if (c[1]) java.io.File(filesDir, "importes.tsv").delete()
                if (c[2]) java.io.File(filesDir, "marques.tsv").delete()
                if (c[3]) java.io.File(filesDir, "evenements.log").delete()
                if (c[4]) try { contentResolver.delete(android.provider.MediaStore.Files.getContentUri("external"), "${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${android.provider.MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf("photos_%.gpx", "Documents/TRACE_PHOTO/")) } catch (_: Exception) {}
                tick()
                Toast.makeText(this, "✔ Remise à zéro faite", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun montrerSablier() {
        if (sablierWeb == null) sablierWeb = android.webkit.WebView(this).apply { setBackgroundColor(0); settings.javaScriptEnabled = true; loadUrl("file:///android_asset/hourglass.html") }.also { sablier.addView(it, android.widget.FrameLayout.LayoutParams(-1, -1)) }
        sablier.visibility = View.VISIBLE
    }
    private fun hg(i: Int, n: Int) { val pct = if (n > 0) i * 100.0 / n else 0.0; sablierWeb?.evaluateJavascript("setP(%.1f,true)".format(java.util.Locale.US, pct), null) }

    private var autoFait = false
    private fun montrerCrash() {
        val f = java.io.File(filesDir, "crash.txt"); if (!f.exists()) return
        val s = f.readText().take(1500); f.delete()
        android.app.AlertDialog.Builder(this).setTitle("Erreur précédente").setMessage(s).setPositiveButton("OK", null).show()
    }

    override fun onResume() {
        super.onResume(); if (essaiFini) return; tick(); montrerCrash(); syncTel(false)
        if (enCours && eta != null) { h.removeCallbacks(tickEta); h.post(tickEta) }
        Sauvegarde.siBesoin(this)
        Thread { val v = MiseAJour.verifier(this)
            runOnUiThread { if (v != null) { majBandeau.text = T.f("maj_bandeau", v); majBandeau.visibility = View.VISIBLE } else majBandeau.visibility = View.GONE } }.start()
        if (!autoFait && sp.getBoolean("auto", false) && !enCours && carteDetectee() != null && sp.getString("arbre", null) != null) { autoFait = true; lancer(false) }
    }
    override fun onPause() { super.onPause(); if (essaiFini) return; h.removeCallbacks(tickR); h.removeCallbacks(tickEta); if (!sansSauve) sauveReglages() }

    private fun sauveReglages() { sp.edit().putString("fuseau", etFuseau.text.toString()).putString("decal", etDecal.text.toString()).putBoolean("sans", cbSans.isChecked).putBoolean("sup", cbSup.isChecked).putBoolean("lieu", cbLieu.isChecked).putBoolean("ren", cbRen.isChecked).putBoolean("auto", cbAuto.isChecked).putBoolean("coord", cbCoord.isChecked).putBoolean("vois", cbVois.isChecked).putBoolean("eco", cbEco.isChecked).putBoolean("lisse", cbLisse.isChecked).putBoolean("tel", cbTel.isChecked).putBoolean("parapp", cbParApp.isChecked).putString("album", etAlbum.text.toString().trim()).putInt("prog_d", (etPd.text.toString().toIntOrNull() ?: 8).coerceIn(0, 23)).putInt("prog_f", (etPf.text.toString().toIntOrNull() ?: 20).coerceIn(0, 23)).apply(); Programme.armer(this) }

    private val tickR = Runnable { tick() }
    private fun tick() {
        val on = TraceService.actif
        btnTrace.text = T.t(if (on) "stop" else "go")
        btnTrace.background = fond(Color.parseColor(if (on) "#C62828" else "#2E7D32"))
        if (on) {
            val d = if (TraceService.dernierFix == 0L) T.t("fix_attente") else ago((System.currentTimeMillis() - TraceService.dernierFix) / 1000)
            if (System.currentTimeMillis() - kmQuand > 30_000) { kmQuand = System.currentTimeMillis()
                kmCache = try { sp.getString("fichier", null)?.let { f -> Trace.km(Trace.lireFichier(java.io.File(f))) } ?: 0.0 } catch (_: Exception) { 0.0 } }
            etat.text = (if (TraceService.dernierFix == 0L) T.f("etat_attente", TraceService.points) else T.f("etat_on", TraceService.points, d)) + T.f("km_trace", kmCache)
        } else {
            val fs = Trace.dir(this).listFiles { x -> x.name.endsWith(".gpx") } ?: emptyArray()
            etat.text = T.f("etat_off", fs.size, fs.sumOf { Trace.lireFichierCompte(it) })
            restoBtn.visibility = if (fs.isEmpty() && !java.io.File(filesDir, "importes.tsv").exists()) View.VISIBLE else View.GONE
        }
        val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        when {
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED && !Oubli.toujoursAutorise(this) -> {
                avert.text = T.t("avert_toujours"); avert.setOnClickListener { demanderToujours(true) }; avert.visibility = View.VISIBLE }
            !pm.isIgnoringBatteryOptimizations(packageName) && (on || fs0(this)) -> {
                avert.text = T.t("avert_batt"); avert.setOnClickListener { reglerBatterie() }; avert.visibility = View.VISIBLE }
            else -> avert.visibility = View.GONE
        }
        val v = carteDetectee()
        carte.text = when { enCours -> carte.text; sp.getString("arbre", null) != null -> T.f("carte_ok", sp.getString("nomarbre", "") ?: "") ; v != null -> T.f("carte_ok", v.getDescription(this)); else -> T.t("carte_non") }
        h.removeCallbacks(tickR); h.postDelayed(tickR, 3000)
    }
    private fun fs0(c: Context) = (Trace.dir(c).listFiles { x -> x.name.endsWith(".gpx") }?.size ?: 0) > 0
    private fun ago(s: Long) = if (s < 90) T.f("sec", s) else T.f("min", s / 60)

    private fun carteDetectee(): android.os.storage.StorageVolume? {
        val sm = getSystemService(Context.STORAGE_SERVICE) as StorageManager
        return sm.storageVolumes.firstOrNull { it.isRemovable && it.state == "mounted" }
    }

    // ---- trace ----
    override fun onNewIntent(i: Intent?) {
        super.onNewIntent(i)
        if (essaiFini) return
        if (i?.action == "com.jmdargere.tracephoto.MARQUER") { i.action = null; h.postDelayed({ marquerIci() }, 400) }
        if (i?.action == "com.jmdargere.tracephoto.DEMARRER") { i.action = null; Oubli.effacerNotif(this); if (!TraceService.actif) h.postDelayed({ basculeTrace() }, 400) }
    }
    private fun basculeTrace() {
        if (TraceService.actif) { startService(Intent(this, TraceService::class.java).setAction("STOP")); h.postDelayed({ tick() }, 800); return }
        val need = ArrayList<String>()
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isNotEmpty()) { Toast.makeText(this, T.t("perm"), Toast.LENGTH_LONG).show(); requestPermissions(need.toTypedArray(), RC_LOC); return }
        demarre()
    }
    private fun demarre() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        if (!lm.isLocationEnabled) {
            android.app.AlertDialog.Builder(this).setTitle("📍").setMessage(T.t("gps_off"))
                .setPositiveButton(T.t("gps_off_b")) { _, _ -> try { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Exception) {} }
                .setNegativeButton(T.t("annuler"), null).show()
            return
        }
        Oubli.effacerNotif(this)
        startForegroundService(Intent(this, TraceService::class.java)); h.postDelayed({ tick() }, 800)
    }
    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        if (essaiFini) return
        if (rc == RC_LOC && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) demarre()
        if (rc == 9) { recreate(); return }
        if (rc == RC_TEL) { if (Telephone.ok(this)) syncTel(true) else { cbTel.isChecked = false; sp.edit().putBoolean("tel", false).apply(); Toast.makeText(this, "Autorisations refusées : photos du téléphone non ajoutées.", Toast.LENGTH_LONG).show() } }
    }

    /** Ajoute au carnet les nouvelles photos de la caméra du téléphone (en arrière-plan). */
    private fun syncTel(annonce: Boolean) {
        if (!sp.getBoolean("tel", false) || !Telephone.ok(this)) return
        Thread { val n = try { Telephone.synchroniser(this) } catch (_: Exception) { 0 }
            if (n > 0 || annonce) runOnUiThread { Toast.makeText(this, "📱 $n photo(s) du téléphone ajoutée(s) au carnet", Toast.LENGTH_LONG).show() } }.start()
    }

    // ---- géolocalisation ----
    private fun lancer(choisir: Boolean) {
        if (enCours) return
        sauveReglages()
        val s = sp.getString("arbre", null)
        if (!choisir && s != null) {
            val u = Uri.parse(s)
            if (accessible(u)) { demarreTri(u); return }
        }
        val v = carteDetectee()
        val it = if (!choisir && v != null && Build.VERSION.SDK_INT >= 29) v.createOpenDocumentTreeIntent() else Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        Toast.makeText(this, T.t("carte_choisir"), Toast.LENGTH_LONG).show()
        startActivityForResult(it, RC_DOSSIER)
    }
    private fun accessible(u: Uri) = try {
        contentResolver.persistedUriPermissions.any { it.uri == u && it.isWritePermission } &&
        contentResolver.query(android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(u, android.provider.DocumentsContract.getTreeDocumentId(u)), arrayOf("document_id"), null, null, null)?.use { true } == true
    } catch (_: Exception) { false }

    override fun onActivityResult(rc: Int, res: Int, d: Intent?) {
        if (essaiFini) return
        if (rc == RC_CALIB) { if (res == RESULT_OK && d?.data != null) calibPhoto(d.data!!); return }
        if (rc == RC_RESTO) { if (res == RESULT_OK && d?.data != null) restaurerDepuis(d.data!!); return }
        if (rc == RC_AUTH) { if (res == RESULT_OK) supprimerMaintenant(); return }
        if (rc == RC_DOSSIER && res == RESULT_OK && d?.data != null) {
            val u = d.data!!
            try { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) {}
            sp.edit().putString("arbre", u.toString()).putString("nomarbre", android.provider.DocumentsContract.getTreeDocumentId(u)).apply()
            demarreTri(u)
        }
    }

    private fun demarreTri(u: Uri) {
        enCours = true
        banniere.visibility = View.GONE; bilanTxt.visibility = View.GONE
        barre.visibility = View.VISIBLE; montrerSablier(); barre.isIndeterminate = true; btnStop.visibility = View.VISIBLE
        btnGeo.isEnabled = false; btnGeo.alpha = 0.5f; btnSansPos.visibility = View.GONE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        carte.text = T.t("lecture")
        val auto = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000
        val fz = etFuseau.text.toString().trim().toDoubleOrNull()
        val offSec = if (fz != null) (fz * 3600).toInt() else auto
        val dec = etDecal.text.toString().trim().toIntOrNull() ?: 0
        if (TraceService.actif) { startService(Intent(this, TraceService::class.java).setAction("STOP")) }
        val g = Geoloc(this, u, offSec, dec, cbLieu.isChecked, cbRen.isChecked, cbCoord.isChecked, cbSans.isChecked, fz == null, cbVois.isChecked, etAlbum.text.toString().trim().ifBlank { "Fuji X-E4" }, cbParApp.isChecked, Lieux.disponible(this)); travail = g; dernierGeo = g; dernierBilan = null
        dernierArbre = u; dernierVisu = null; btnCarteVue.visibility = View.GONE
        Thread {
            if (TraceService.actif) Thread.sleep(1500)
            val pts = Trace.lireTout(this)
            if (pts.isEmpty()) { h.post { fin(null, T.t("pas_trace"), "#E65100") }; return@Thread }
            var lieuxOk = false
            if (cbLieu.isChecked || cbRen.isChecked) { h.post { carte.text = T.t("dl_lieux") }; lieuxOk = Lieux.assurer(this); g.lieuxOk = lieuxOk }
            h.post { carte.text = T.t("recherche") }
            val liste = g.lister()
            if (liste.isEmpty()) { h.post { fin(null, T.t("pas_photo"), "#E65100") }; return@Thread }
            h.post { barre.isIndeterminate = false; barre.max = liste.size * 2
                eta = Eta(); resteTxt.text = T.t("reste_calc"); resteTxt.visibility = View.VISIBLE; h.removeCallbacks(tickEta); h.post(tickEta) }
            val b = g.traiter(liste, pts) { i, n -> h.post { barre.progress = i; hg(i, n); eta?.maj(i * 100.0 / n)
                val m = n / 2; carte.text = if (i <= m) T.f("lecture_ph", i, m) else T.f("copie_ph", i - m, m) } }
            dernierVisu = Trace.exporterVisu(this, pts, b.wpts)
            h.post { fin(b, T.t(if (g.annule) "arrete" else "fini"), if (g.annule) "#E65100" else "#2E7D32") }
        }.start()
    }

    private fun ouvrirDossier() {
        val t = dernierArbre ?: return
        val d = android.provider.DocumentsContract.buildDocumentUriUsingTree(t, android.provider.DocumentsContract.getTreeDocumentId(t))
        try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(d, "vnd.android.document/directory").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        catch (_: Exception) {
            try { startActivity(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra("android.provider.extra.INITIAL_URI", d)) } catch (_: Exception) {}
        }
    }

    private fun ouvrirCarte() {
        val u = dernierVisu ?: return
        try {
            val i = Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/gpx+xml").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, T.t("carte_info")))
        } catch (_: Exception) { Toast.makeText(this, T.t("pas_carte"), Toast.LENGTH_LONG).show() }
    }

    private fun proposerSuppression() {
        val b = dernierBilan ?: return
        if (!cbSup.isChecked || b.aSupprimer.isEmpty() || dernierGeo?.annule == true) {
            val why = when { !cbSup.isChecked -> T.t("sup_why_opt"); dernierGeo?.annule == true -> T.t("sup_why_stop"); else -> T.t("sup_why_rien") }
            bilanTxt.text = bilanTxt.text.toString() + "\n\nℹ " + why; return
        }
        android.app.AlertDialog.Builder(this).setTitle(T.t("sup_titre")).setMessage(T.f("sup_msg", b.aSupprimer.size))
            .setPositiveButton(T.t("sup_oui")) { _, _ ->
                val km = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
                if (!km.isDeviceSecure) { Toast.makeText(this, T.t("sup_pas_verrou"), Toast.LENGTH_LONG).show() }
                else {
                    @Suppress("DEPRECATION") val i = km.createConfirmDeviceCredentialIntent(T.t("sup_auth_t"), T.t("sup_auth_d"))
                    if (i != null) startActivityForResult(i, RC_AUTH) else Toast.makeText(this, T.t("sup_pas_verrou"), Toast.LENGTH_LONG).show()
                }
            }.setNegativeButton(T.t("sup_non"), null).setCancelable(false).show()
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun marquerIci() {
        var l: android.location.Location? = TraceService.dernierLoc
        if (l == null || System.currentTimeMillis() - l.time > 120_000L) try { val lm = getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            val g = lm.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
            if (g != null && (l == null || g.time > l.time)) l = g } catch (_: Exception) {}
        if (l == null) { Toast.makeText(this, T.t("marque_non"), Toast.LENGTH_LONG).show(); return }
        Trace.marquer(this, l.latitude, l.longitude, System.currentTimeMillis())
        try { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).vibrate(VibrationEffect.createOneShot(150, VibrationEffect.DEFAULT_AMPLITUDE)) } catch (_: Exception) {}
        Toast.makeText(this, T.f("marque_ok", l.latitude, l.longitude), Toast.LENGTH_SHORT).show()
    }

    private fun montrerHisto() {
        val tx = Trace.lireEvt(this).ifBlank { T.t("histo_vide") }
        val tv = TextView(this).apply { text = tx; textSize = 13f; typeface = Typeface.MONOSPACE; setPadding(dp(16), dp(8), dp(16), dp(8)) }
        android.app.AlertDialog.Builder(this).setTitle(T.t("b_histo")).setView(ScrollView(this).apply { addView(tv) }).setPositiveButton("OK", null).show()
    }

    /** Mise à jour : téléchargement dans l'appli puis installateur d'Android ; si ça échoue, le navigateur. */
    private fun installerMaj() {
        val tv = TextView(this).apply { textSize = 16f; setPadding(dp(20), dp(16), dp(20), dp(8)); text = T.f("maj_dl", 0) }
        val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, dp(8), dp(8)); addView(tv); addView(pb) }
        val dlg = android.app.AlertDialog.Builder(this).setTitle("🔄 TRACE PHOTO").setView(lay).setCancelable(false).show()
        Thread {
            try {
                val f = MiseAJour.telecharger(this) { p -> runOnUiThread { pb.progress = p; tv.text = T.f("maj_dl", p) } }
                runOnUiThread { dlg.dismiss() }
                MiseAJour.installer(this, f)
            } catch (e: Exception) {
                Trace.evt(this, "mise à jour : " + (e.message ?: e.javaClass.simpleName))
                runOnUiThread { dlg.dismiss(); Toast.makeText(this, T.t("maj_echec"), Toast.LENGTH_LONG).show(); MiseAJour.navigateur(this) }
            }
        }.start()
    }

    /** Roadbook : un seul bouton. Confirme le voyage trouvé, crée le PDF, puis propose de l'ouvrir ou de le partager (avec le GPX du voyage). */
    private fun roadbook() {
        Thread {
            val v = try { Roadbook.dernierVoyage(this) } catch (_: Exception) { null }
            runOnUiThread {
                if (v == null) { Toast.makeText(this, "Rien à mettre dans le roadbook : fais d'abord une trace ou importe des photos.", Toast.LENGTH_LONG).show(); return@runOnUiThread }
                val txt = "Ton dernier voyage : " + Roadbook.periode(v) + "\n" + v.jours.size + " jour(s), %.0f km, ".format(java.util.Locale.FRANCE, v.km) + v.nbPhotos + " photo(s).\n\nLe roadbook est un PDF : une couverture avec la carte du voyage, puis pour chaque jour la carte, les chiffres, les étapes et les plus belles photos. Il faut internet pour les cartes."
                android.app.AlertDialog.Builder(this).setTitle("📔 Créer mon roadbook").setMessage(txt)
                    .setPositiveButton("CRÉER") { _, _ -> fabriquerRoadbook(v) }.setNegativeButton(T.t("annuler"), null).show()
            }
        }.start()
    }
    private fun fabriquerRoadbook(v: Roadbook.Voyage) {
        val tv = TextView(this).apply { textSize = 16f; setPadding(dp(20), dp(16), dp(20), dp(8)); text = "Préparation…" }
        val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val rt = TextView(this).apply { textSize = 14f; setPadding(dp(20), dp(4), dp(20), dp(8)); setTextColor(Color.parseColor("#1565C0")) }
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, dp(8), dp(8)); addView(tv); addView(pb); addView(rt) }
        val dlg = android.app.AlertDialog.Builder(this).setTitle("📔 Roadbook").setView(lay).setCancelable(false).show()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val e = Eta()
        val tic = object : Runnable { override fun run() { val r = e.reste(); rt.text = if (r < 0) "" else T.f("reste", duree(r)); h.postDelayed(this, 500) } }
        h.post(tic)
        Thread {
            val u = try { Roadbook.creer(this, v) { t, pct -> runOnUiThread { tv.text = t; pb.progress = pct; e.maj(pct.toDouble()) } } } catch (x: Exception) { Trace.evt(this, "roadbook : " + x); null }
            runOnUiThread {
                h.removeCallbacks(tic); dlg.dismiss(); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (u == null) { Toast.makeText(this, "Le roadbook n'a pas pu être créé.", Toast.LENGTH_LONG).show(); return@runOnUiThread }
                try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90).startTone(ToneGenerator.TONE_PROP_ACK, 400) } catch (_: Exception) {}
                android.app.AlertDialog.Builder(this).setTitle("✅ Roadbook prêt")
                    .setMessage("Il est enregistré dans Documents/TRACE_PHOTO.\n\nTu peux l'ouvrir ou l'envoyer (WhatsApp, mail…), avec ou sans le fichier GPX du voyage.")
                    .setPositiveButton("📤 ENVOYER") { _, _ -> partagerRoadbook(u, v, false) }
                    .setNeutralButton("📤 ENVOYER + GPX") { _, _ -> partagerRoadbook(u, v, true) }
                    .setNegativeButton("📖 OUVRIR") { _, _ -> try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (_: Exception) { Toast.makeText(this, "Aucune appli ne sait ouvrir les PDF sur ce téléphone.", Toast.LENGTH_LONG).show() } }
                    .show()
            }
        }.start()
    }
    private fun partagerRoadbook(u: Uri, v: Roadbook.Voyage, avecGpx: Boolean) {
        Thread {
            val g = if (avecGpx) try { Trace.exporterGpx(this, null, v.jours.map { it.cle }) } catch (_: Exception) { null } else null
            runOnUiThread {
                val i = if (g == null) Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, u)
                    else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(u, g))
                i.putExtra(Intent.EXTRA_SUBJECT, "Roadbook " + Roadbook.periode(v)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                try { startActivity(Intent.createChooser(i, "Envoyer le roadbook")) } catch (_: Exception) {}
            }
        }.start()
    }

    private fun reglerBatterie() {
        try { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
        catch (_: Exception) { try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Exception) {} }
    }

    private fun sauvegarderMaintenant() {
        Thread { val n = Sauvegarde.faire(this)
            runOnUiThread { Toast.makeText(this, if (n >= 0) T.f("sauv_ok", n) else T.t("sauv_err"), Toast.LENGTH_LONG).show() } }.start()
    }
    private fun restaurer() {
        Toast.makeText(this, T.t("resto_info"), Toast.LENGTH_LONG).show()
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"; putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed"))
            // ouvre directement le dossier Documents/TRACE_PHOTO
            try { putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents/TRACE_PHOTO")) } catch (_: Exception) {} }
        try { startActivityForResult(i, RC_RESTO) } catch (_: Exception) {}
    }
    private fun restaurerDepuis(u: Uri) {
        Thread {
            try { val n = Sauvegarde.restaurer(this, u)
                runOnUiThread { Toast.makeText(this, T.f("resto_ok", n), Toast.LENGTH_LONG).show()
                    // la visionneuse et le journal doivent pouvoir relire les photos déjà importées (l'appli réinstallée n'en est plus « propriétaire »)
                    sansSauve = true   // les réglages restaurés ne doivent pas être écrasés par ceux de l'écran
                    if (!Telephone.ok(this)) requestPermissions(Telephone.permissions(), 9) else recreate() } }
            catch (e: Exception) { runOnUiThread { Toast.makeText(this, T.f("resto_err", e.message ?: ""), Toast.LENGTH_LONG).show() } }
        }.start()
    }

    /** Liste des photos restées sans position après l'import. */
    private fun voirSansPos() {
        val b = dernierBilan ?: return
        val hf = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.FRANCE)
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), dp(8)) }
        lay.addView(txt(T.t("sanspos_info"), 14f, Color.parseColor("#546E7A")).apply { setPadding(0, 0, 0, dp(8)) })
        for (x in b.sansPosListe.sortedBy { it.t ?: 0L }) {
            val quand = x.t?.let { hf.format(java.util.Date(it)) } ?: "?"
            lay.addView(txt("❔ ${x.nom}\n    🕓 $quand" + (if (x.uri == null) "\n    " + T.t("sanspos_noncopie") else ""), 15f).apply {
                setPadding(dp(6), dp(10), dp(6), dp(10))
                x.uri?.let { u -> setTextColor(Color.parseColor("#1565C0")); setOnClickListener {
                    try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (_: Exception) {} } } })
        }
        android.app.AlertDialog.Builder(this).setTitle(T.t("sanspos_titre") + " (" + b.sansPosListe.size + ")").setView(ScrollView(this).apply { addView(lay) }).setPositiveButton(T.t("ok"), null).show()
    }

    /** Export GPX : toute la trace ou un jour, puis « Envoyer vers… » (Lightroom, Drive, e-mail…). */
    private fun exporterGpx() {
        Thread {
            val pts = Trace.lireTout(this)
            val jf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            val jours = pts.groupBy { jf.format(java.util.Date(it.t)) }.toSortedMap(compareByDescending { it })
            runOnUiThread {
                if (pts.isEmpty()) { Toast.makeText(this, T.t("gpx_vide"), Toast.LENGTH_LONG).show(); return@runOnUiThread }
                val cles = listOf<String?>(null) + jours.keys.toList()
                val noms = arrayOf(T.f("gpx_tout", pts.size)) + jours.map { (j, v) -> T.f("gpx_jour", j, v.size, Trace.km(v)) }
                android.app.AlertDialog.Builder(this).setTitle(T.t("gpx_choix")).setItems(noms) { _, w -> envoyerGpx(cles[w]) }.setNegativeButton(T.t("annuler"), null).show()
            }
        }.start()
    }
    private fun envoyerGpx(jour: String?) {
        Thread {
            val u = try { Trace.exporterGpx(this, jour) } catch (_: Exception) { null }
            runOnUiThread {
                if (u == null) { Toast.makeText(this, T.t("gpx_vide"), Toast.LENGTH_LONG).show(); return@runOnUiThread }
                val nom = try { contentResolver.query(u, arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } } catch (_: Exception) { null } ?: ""
                Toast.makeText(this, T.f("gpx_ok", nom.removeSuffix(".gpx")), Toast.LENGTH_LONG).show()
                val i = Intent(Intent.ACTION_SEND).setType("application/gpx+xml").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                try { startActivity(Intent.createChooser(i, T.t("gpx_partager"))) } catch (_: Exception) {}
            }
        }.start()
    }

    private fun demanderToujours(force: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 29 && (force || checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED)) {
            Toast.makeText(this, T.t("toujours_msg"), Toast.LENGTH_LONG).show()
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Exception) {}
        }
    }

    private fun nettoyerCarte() {
        if (enCours) return
        val s = sp.getString("arbre", null)
        if (s == null || !accessible(Uri.parse(s))) { Toast.makeText(this, T.t("carte_choisir"), Toast.LENGTH_LONG).show(); lancer(true); return }
        enCours = true; carte.text = T.t("recherche"); barre.visibility = View.VISIBLE; barre.isIndeterminate = true
        val u = Uri.parse(s)
        val g = Geoloc(this, u, 0, 0, false, false, false, true, false, false, "Fuji X-E4", false, false)
        Thread {
            val b = try { g.preparerSuppression(g.lister()) } catch (_: Exception) { Bilan() }
            h.post {
                enCours = false; barre.visibility = View.GONE; carte.text = ""
                dernierGeo = g; dernierBilan = b
                bilanTxt.text = T.f("sup_trouves", b.aSupprimer.size); bilanTxt.visibility = View.VISIBLE
                proposerSuppression()
            }
        }.start()
    }

    private fun supprimerMaintenant() {
        val g = dernierGeo ?: return; val b = dernierBilan ?: return
        enCours = true; barre.visibility = View.VISIBLE; montrerSablier(); barre.isIndeterminate = false; barre.max = b.aSupprimer.size
        Thread {
            g.annule = false
            g.supprimerOriginaux(b) { i, n -> h.post { barre.progress = i; hg(i, n); carte.text = T.f("traite", i, n) } }
            val reste = try { g.lister().size } catch (_: Exception) { -1 }
            h.post {
                enCours = false; barre.visibility = View.GONE; sablier.visibility = View.GONE; carte.text = ""
                var t = bilanTxt.text.toString() + T.f("bilan_sup", b.supprimees) + (if (reste >= 0) "\n🔎 " + T.f("sup_reste", reste) else "")
                if (b.echecSupp > 0) t += T.f("bilan_sup_echec", b.echecSupp) + (if (b.errSupp.isNotEmpty()) "\n⚠ " + b.errSupp else "") + (if (b.copieAbsente > 0) "\n⚠ " + T.f("sup_copie_abs", b.copieAbsente) else "")
                bilanTxt.text = t; b.aSupprimer.clear()
                banniere.text = T.t("fini"); banniere.background = fond(Color.parseColor("#2E7D32"))
                try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90).startTone(ToneGenerator.TONE_PROP_ACK, 600) } catch (_: Exception) {}
            }
        }.start()
    }

    private fun fin(b: Bilan?, titre: String, couleur: String) {
        enCours = false; btnGeo.isEnabled = true; btnGeo.alpha = 1f; barre.visibility = View.GONE; sablier.visibility = View.GONE; btnStop.visibility = View.GONE
        eta = null; h.removeCallbacks(tickEta); resteTxt.visibility = View.GONE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        banniere.text = titre; banniere.background = fond(Color.parseColor(couleur)); banniere.visibility = View.VISIBLE
        if (b != null) {
            var t = T.f("bilan2", b.avecPos - b.estimees, b.estimees, b.sansPos) + T.f("bilan_det", b.importees, b.verifiees, b.deja, b.sansDate, b.erreurs)
            if (b.lieux.isNotEmpty()) t += T.f("bilan_lieux", b.lieux.entries.sortedByDescending { it.value }.joinToString("\n") { "• ${it.key} : ${it.value}" })
            else if ((cbLieu.isChecked || cbRen.isChecked) && !Lieux.disponible(this)) t += "\n\n" + T.t("pas_lieux")
            bilanTxt.text = t; bilanTxt.visibility = View.VISIBLE
            dernierBilan = b
            if (b.sansPosListe.isNotEmpty()) { btnSansPos.text = T.f("b_sanspos", b.sansPosListe.size); btnSansPos.visibility = View.VISIBLE }
            Thread { Sauvegarde.faire(this) }.start()
        }
        carte.text = ""
        if (b != null && dernierVisu != null) btnCarteVue.visibility = View.VISIBLE
        try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90).startTone(ToneGenerator.TONE_PROP_ACK, 600) } catch (_: Exception) {}
        if (b != null) h.postDelayed({ proposerSuppression() }, 700)
        try { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE)) } catch (_: Exception) {}
        try { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) } catch (_: Exception) {}
    }
}
