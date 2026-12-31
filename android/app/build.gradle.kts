import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.zenfrogstudio.zswitch"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.zenfrogstudio.zswitch"
        minSdk = 31
        targetSdk = 36
        versionCode = (System.getenv("ZSWITCH_BUILD") ?: "1").toInt()
        versionName = "1.0.$versionCode"
        // The speech library has native code. 64-bit ARM is every phone it can run on; x86 is the virtual phone in tests.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The owner of the real key signs it anew. This one is only good for tests.
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "TRIAL", "false")
        }
        // Exactly the release, except that it can listen to a recording instead of the microphone. For the virtual phone.
        create("trial") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            buildConfigField("boolean", "TRIAL", "true")
        }
        debug { buildConfigField("boolean", "TRIAL", "false") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    lint { abortOnError = true }
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

/** Fetches the speech model while building, so the app itself never needs the network. */
abstract class SpeechModel : DefaultTask() {
    @get:Input abstract val address: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction
    fun fetch() {
        val bytes = URI(address.get()).toURL().openStream().use { it.readBytes() }
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        if (sha256.get().isEmpty()) logger.warn("::warning::Pin the speech model in gradle.properties: zswitch.model.sha256=$hash")
        else check(hash == sha256.get()) { "The speech model is not the one that was checked before: $hash" }
        val home = output.get().asFile.resolve("model")
        home.deleteRecursively()
        ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.filter { !it.isDirectory }.forEach { entry ->
                // Everything in the archive is in one folder, which carries the model's name.
                val file = home.resolve(entry.name.substringAfter('/')).canonicalFile
                check(file.startsWith(home.canonicalFile)) { "Outside its folder: ${entry.name}" }
                file.parentFile.mkdirs()
                file.outputStream().use { zip.copyTo(it) }
            }
        }
    }
}

val speechModel = tasks.register<SpeechModel>("speechModel") {
    address = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
    sha256 = providers.gradleProperty("zswitch.model.sha256").orElse("")
}
androidComponents.onVariants { it.sources.assets?.addGeneratedSourceDirectory(speechModel, SpeechModel::output) }

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime)
    implementation(libs.coroutines.android)
    implementation(libs.vosk.android) { artifact { type = "aar" }; isTransitive = false }
    implementation(libs.jna) { artifact { type = "aar" } }
}
