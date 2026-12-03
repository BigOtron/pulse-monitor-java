plugins {
    // Lets Gradle download JDK 21 automatically on a computer that does not have it.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories { mavenCentral() }
}

rootProject.name = "pulse-monitor"

include("monitor-common", "monitor-agent", "monitor-server", "monitor-client")
