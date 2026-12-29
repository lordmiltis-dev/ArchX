import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.3.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.0"   // immer wie die Kotlin-Version
    id("org.jetbrains.compose") version "1.10.0"                 // TODO: neueste stabile Version prüfen
    id("com.google.protobuf") version "0.9.4"
}

group = "dev.archx"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
    google()
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("com.google.protobuf:protobuf-kotlin:4.28.3")

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(21)
}

tasks.test {
    useJUnitPlatform()
    // die Oberflächentests zeichnen viel und hängen nicht voneinander ab
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 4).coerceIn(1, 4)
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:4.28.3"
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                create("kotlin")
            }
        }
    }
}

// Nur das GUI-Protokoll: die GUI darf showfile.proto & Co. nicht kennen (Modularität).
sourceSets {
    main {
        proto {
            srcDir("../schema")
            include("gui_link.proto")
        }
    }
}

compose.desktop {
    application {
        mainClass = "archx.gui.ui.MainKt"
    }
}
