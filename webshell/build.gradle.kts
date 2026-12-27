// Modelo das APKs geradas pelo JuLogic Studio: um WebView que mostra assets/www.
// É compilado uma vez e vai dentro da app; no telemóvel só se trocam ficheiros e se assina.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "ao.julogic.webshell"
    compileSdk = 36

    defaultConfig {
        applicationId = "ao.julogic.webshell"
        minSdk = 21
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false // sem assinatura: a app assina o resultado
        }
    }

    lint {
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
