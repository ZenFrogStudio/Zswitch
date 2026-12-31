import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { alias(libs.plugins.kotlin.jvm) }

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.vosk.desktop)
}

// Where the speech model and the spoken samples are, for the hearing test. Without them that test is skipped.
tasks.test {
    listOf("ZSWITCH_MODEL", "ZSWITCH_SAMPLES").forEach { name -> System.getenv(name)?.let { environment(name, it); inputs.property(name, it) } }
    testLogging { events("passed", "skipped", "failed"); showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
