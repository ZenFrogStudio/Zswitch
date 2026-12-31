import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// A stand-in for the Claude app on the virtual phone, where the real one can't be installed. It is never published.
android {
    namespace = "com.zenfrogstudio.zswitch.standin"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.anthropic.claude"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "stand-in"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
