// Lecture des sources IPTV (M3U, Xtream, Stalker, guide XMLTV) en flux, sans tout charger en mémoire. Kotlin pur.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(21) }

dependencies {
    api(libs.okhttp)
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
    testImplementation(project(":core:testing"))
}
