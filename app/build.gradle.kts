plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "it.franc.casttokodi"
    compileSdk = 35

    defaultConfig {
        applicationId = "it.franc.casttokodi"
        minSdk = 33 // uso personale, Android 13 o più recente
        targetSdk = 35
        // Su GitHub Actions cresce a ogni build, così ogni APK si installa sopra il precedente. La versione di prova
        // (prova.yml) passa VERSION_CODE: il numero della prossima build di apk.yml, così sta sopra l'ultima release
        // e la release vera che verrà dopo (stesso numero o più alto) si installa sopra la prova
        versionCode = (System.getenv("VERSION_CODE") ?: System.getenv("GITHUB_RUN_NUMBER"))?.toInt() ?: 1
        // Il nome è la prima sezione "## X.Y.Z" di CHANGELOG.md, la stessa che dà il nome alla release; la versione di
        // prova aggiunge VERSION_SUFFIX (es. "-prova.3"), che il controllo degli aggiornamenti ignora
        versionName = rootProject.file("CHANGELOG.md").readLines()
            .firstNotNullOf { Regex("^## (\\d+\\.\\d+\\.\\d+)").find(it)?.groupValues?.get(1) } +
            System.getenv("VERSION_SUFFIX").orEmpty()
    }

    // Su GitHub Actions la chiave arriva dai secrets (vedi apk.yml): stessa firma a ogni build,
    // così l'APK si aggiorna senza disinstallare. Senza, resta la chiave debug.
    signingConfigs {
        System.getenv("KEYSTORE_FILE")?.let { path ->
            create("casttokodi") {
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "casttokodi"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfigs.findByName("casttokodi")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

// Solo per i test (app/src/test), non entra nell'APK
dependencies {
    testImplementation("junit:junit:4.13.2")
    // org.json di Android nei test sulla JVM è vuoto: serve quello vero per il Kodi finto (KodiTest, StreamsTest)
    testImplementation("org.json:json:20240303")
}
