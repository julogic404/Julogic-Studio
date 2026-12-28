/*
 * Copyright 2026 JuLogic 404
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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

