plugins {
    application
}

repositories {
    mavenCentral()
}

dependencies {
    // JSON records
    implementation(libs.jackson.databind)
    // statistical tests
    implementation(libs.commons.math)
    // NSGA-II
    implementation(libs.jmetal.algorithm) {
        // not needed for NSGA-II
        exclude(group = "org.knowm.xchart")
        exclude(group = "nz.ac.waikato.cms.weka")
        exclude(group = "com.fuzzylite")
        exclude(group = "com.github.chwagnlucid")
        exclude(group = "org.uma.jmetal", module = "jmetal-problem")
    }

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

application {
    mainClass = "spsp.App"
    applicationName = "spsp"
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-serial"))
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    // the tests read data/ from the repo root
    workingDir = rootDir
}
