plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "ao.julogic.terminal"
    resourcePrefix = "jlt_"
    compileSdk = 36

    defaultConfig {
        minSdk = 21
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget("17"))
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.drawerlayout)

    // Terminal real (PTY + emulador VT100/xterm do Termux), via JitPack (ver settings.gradle.kts).
    // A versão muda-se num único sítio: gradle/libs.versions.toml.
    implementation(libs.termux.terminal.view)
}
