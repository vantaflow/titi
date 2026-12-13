// Guide TV en grille : moteur de mise en page (Kotlin pur, testé sur la JVM) et vue dessinée sur mesure.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.titi.feature.epg"
    compileSdk = 37
    defaultConfig { minSdk = 23 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    testImplementation(libs.junit)
}
