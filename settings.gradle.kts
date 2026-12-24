pluginManagement {
    repositories {
        mavenLocal()
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.kikugie.dev/releases")
        maven("https://maven.fabricmc.net/")
        maven("https://maven.architectury.dev")
        maven("https://maven.minecraftforge.net")
        maven("https://maven.neoforged.net/releases/")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" // Checks for Up to Data Gradle
    id("gg.meza.stonecraft") version "1.15.15"
    id("dev.kikugie.stonecutter") version "0.10.1"
}

stonecutter {
    centralScript = "build.gradle.kts"
    kotlinController = true
    shared {
        version("26.4-fabric", "26.4")
        vcsVersion = "26.4-fabric"
    }
    create(rootProject)
}

rootProject.name = "AccurateMaps"
