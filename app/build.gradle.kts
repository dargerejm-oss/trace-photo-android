plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.jmdargere.tracephoto"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.jmdargere.tracephoto"
        minSdk = 29
        targetSdk = 34
        versionCode = 35
        versionName = "4.2.2"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // Clé privée : jamais dans le dépôt. Sur GitHub, le workflow la décode depuis les secrets
    // KEYSTORE_B64 / KEYSTORE_PASSWORD et donne son chemin dans KEYSTORE_FILE.
    val ksFile = System.getenv("KEYSTORE_FILE")
    val ksPass = System.getenv("KEYSTORE_PASSWORD")
    val avecCle = ksFile != null && ksPass != null && file(ksFile).exists()
    if (!avecCle && System.getenv("CI") == "true") throw GradleException("Clé privée absente : ajouter les secrets KEYSTORE_B64 et KEYSTORE_PASSWORD dans GitHub.")
    signingConfigs {
        create("fixe") {
            if (avecCle) {
                storeFile = file(ksFile!!)
                storePassword = ksPass
                keyAlias = "tracephoto"
                keyPassword = ksPass
            }
        }
    }
    buildTypes {
        // sans la clé (essais sur l'ordinateur), la clé de test d'Android Studio est utilisée
        debug { if (avecCle) signingConfig = signingConfigs.getByName("fixe") }
        release { isMinifyEnabled = false; if (avecCle) signingConfig = signingConfigs.getByName("fixe") }
    }
}

dependencies {
    implementation("androidx.exifinterface:exifinterface:1.3.7")
}
