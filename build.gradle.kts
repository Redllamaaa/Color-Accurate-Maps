import gg.meza.stonecraft.mod
import me.modmuss50.mpp.ReleaseType

plugins {
    id("gg.meza.stonecraft")
}

modSettings {
    accessWidenerLocation = project.rootProject.layout.projectDirectory.file("src/main/resources/accesswideners/26.3.accesswidener")

    clientOptions {
        fov = 90
        guiScale = 3
        narrator = false
        musicVolume = 0.0
    }

}

java {
    withSourcesJar()

    val javaVersion = 25

    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaVersion))
    }

    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

publishMods {
    type=ReleaseType.STABLE

    modrinth {
         requires("fabric-api")
    }

    curseforge {
         client = true
         server = true
         requires("fabric-api")
    }
}
