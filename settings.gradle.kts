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
rootProject.name = "VidxSrot-Peak"
include(":app", ":core:model", ":core:network", ":core:extractor", ":core:player",
        ":core:database", ":core:community", ":core:sabr", ":feature:home", ":feature:watch")
