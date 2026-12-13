// Projet Android de TITI. Chaque module a un rôle précis (voir docs/chantiers/titi/conception.md, D-2) ;
// les modules suivants (core:parse, core:data, core:player, core:cloud, feature:epg) arrivent avec leurs stories.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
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
