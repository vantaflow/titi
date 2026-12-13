// Lecture des sources IPTV (M3U, Xtream, Stalker, guide XMLTV) en flux, sans tout charger en mémoire. Kotlin pur.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin { jvmToolchain(21) }

dependencies {
    api(libs.okhttp)
    testImplementation(libs.junit)
    testImplementation(project(":core:testing"))
}
