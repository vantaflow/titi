// Faux fournisseur IPTV (M3U, Xtream, Stalker) pour les tests : aucune donnée ni identifiant réels.
// Les autres modules l'ajoutent en testImplementation.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin { jvmToolchain(21) }

dependencies {
    api(libs.mockwebserver)
    testImplementation(libs.junit)
}
