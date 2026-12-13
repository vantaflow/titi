// Types de données partagés par toute l'appli (chaîne, programme, liste…). Kotlin pur : testable sans Android.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin { jvmToolchain(21) }

dependencies {
    testImplementation(libs.junit)
}
