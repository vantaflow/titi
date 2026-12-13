// Dialogue avec le site titi.ipitivi.com : enregistrement de la télé, code télé, réception des listes.
// Kotlin pur (sans Android) : testé sur la JVM contre un faux serveur.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(21) }

dependencies {
    api(libs.okhttp)
    api(libs.coroutines.core)
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.mockwebserver)
}
