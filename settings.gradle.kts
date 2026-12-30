pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "wiki-local"
include(":app", ":feature:backup", ":feature:capture-ocr", ":core:arquivos", ":core:index-graph", ":core:saf", ":core:sync-reconcile", ":feature:editor-reader")
