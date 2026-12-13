// Projet Android de TITI. Chaque module a un rôle précis (voir docs/chantiers/titi/conception.md, D-2) ;
// les modules suivants (core:parse, core:data, core:player, core:cloud, feature:epg) arrivent avec leurs stories.
pluginManagement {
    repositories {
        google()
        // Miroir de Maven Central chez Google, essayé d'abord : Maven Central refuse parfois les machines de GitHub (erreur 429).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Miroir de Maven Central chez Google, essayé d'abord : Maven Central refuse parfois les machines de GitHub (erreur 429).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

rootProject.name = "titi"
include(":app")
include(":core:model")
include(":core:testing")
include(":core:cloud")
include(":core:parse")
include(":core:data")
include(":core:player")
include(":feature:epg")
