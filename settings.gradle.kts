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
        // O terminal (Termux) só existe no JitPack: restrito a esses grupos por segurança.
        maven("https://jitpack.io") {
            content {
                includeGroupByRegex("com\\.termux(\\..*)?")
                includeGroupByRegex("com\\.github\\.termux(\\..*)?")
            }
        }
    }
}

rootProject.name = "jcs"

include(":app")
include(":core:model")
include(":lang:emmet")
include(":lang:highlighter")
include(":lang:intellisense")
include(":terminal")
include(":webshell")

