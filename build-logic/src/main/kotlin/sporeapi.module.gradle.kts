import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm")
    `java-library`
    `maven-publish`
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

group = "eu.sporedev"
version = findProperty("sporeVersion") as String?
    ?: libs.findVersion("spore-api").get().requiredVersion


val jvm = (findProperty("sporeJvm") as String?)?.toInt()
    ?: libs.findVersion("java").get().requiredVersion.toInt()

repositories {
    mavenCentral()
    maven("https://repo.xenondevs.xyz/releases")
    maven("https://repo.aikar.co/content/groups/aikar/")
    maven("https://repo.papermc.io/repository/maven-public/") {
        name = "papermc-repo"
    }
    maven("https://repo.codemc.io/repository/maven-releases/")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(jvm))
    }
    withSourcesJar()
}

kotlin {
    jvmToolchain(jvm)
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(jvm.toString()))
    }
}

publishing {
    repositories {
        maven {
            name = "sporeRepository"

            url = uri(
                if (version.toString().endsWith("-SNAPSHOT")) {
                    "https://repo.sporedev.eu/snapshots"
                } else {
                    "https://repo.sporedev.eu/releases"
                }
            )

            credentials {
                username = System.getenv("MAVEN_NAME")
                password = System.getenv("MAVEN_SECRET")
            }

            authentication {
                create<BasicAuthentication>("basic")
            }
        }
    }

    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "sporeapi-${project.projectDir.name}"
        }
    }
}
