plugins {
    // Lets Gradle download the Java 21 toolchain where no JDK 21 is installed.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "spsp"
