// L'appli TITI pour Android TV.

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Version : lue dans le fichier VERSION à la racine (« 0.1.0 »).
// Code de version = majeur × 10 000 + mineur × 100 + correctif. Même formule que AppVersion.codeOf (core:model),
// qui sert à l'appli pour comparer les versions ; un test vérifie que les deux donnent le même résultat.
val appVersionName: String = rootProject.file("VERSION").readText().trim()
val appVersionCode: Int = appVersionName.split(".").map { it.toInt() }.let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }

// Clé de signature : fournie par la CI (secrets GitHub) dans des variables d'environnement, jamais dans le dépôt.
// Sans ces variables (simple test), la version release n'est pas signée.
val keystorePath: String? = System.getenv("TITI_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }

android {
    // Fichiers en double dans les bibliothèques SMB (smbj, BouncyCastle) : sans effet sur l'appli.
    packaging {
        resources {
            excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST")
        }
    }
    namespace = "com.titi.tv"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.titi.tv"
        minSdk = 23
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (keystorePath != null) {
            create("titi") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("TITI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TITI_KEY_ALIAS")
                keyPassword = System.getenv("TITI_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("titi")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:cloud"))
    implementation(project(":core:data"))
    implementation(project(":core:player"))
    implementation(project(":feature:epg"))
    implementation(libs.media3.ui)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    // Enregistrements sur un partage réseau Windows / NAS (SMB 2 et 3).
    implementation(libs.smbj)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.tv.material)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation("org.json:json:20260814")
    testImplementation(libs.androidx.test.ext)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
