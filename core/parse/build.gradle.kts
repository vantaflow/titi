// Lecture des sources IPTV (M3U, Xtream, Stalker, guide XMLTV) en flux, sans tout charger en mémoire. Kotlin pur.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(21) }

dependencies {
    api(libs.okhttp)
    implementation(libs.serialization.json)
    // XmlPullParser : fourni par Android à l'exécution ; ici seulement pour compiler, et kxml2 pour les tests JVM.
    compileOnly(libs.xmlpull)
    testImplementation(libs.kxml2)
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(project(":core:testing"))
}
