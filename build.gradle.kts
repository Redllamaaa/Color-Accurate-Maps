import gg.meza.stonecraft.mod
import me.modmuss50.mpp.ReleaseType

plugins {
    id("gg.meza.stonecraft")
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.0")
}

tasks.test {
    useJUnitPlatform()
}

modSettings {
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
