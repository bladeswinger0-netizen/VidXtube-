pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal(); maven("https://chaquo.com/maven") }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
rootProject.name = "Srot"
include(":app", ":core:model", ":core:network", ":core:extractor", ":core:player",
        ":core:database", ":core:intelligence", ":core:community", ":core:sabr", ":feature:home", ":feature:watch")
