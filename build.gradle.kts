plugins {
    // One launcher, `spsp`, with every step of the study as a subcommand (`./gradlew installDist`).
    application
}

repositories {
    mavenCentral()
}

dependencies {
    // A dependency is added only with a comment saying why; its version goes in
    // gradle/libs.versions.toml.

    // Records and study summaries are JSON files (spsp.study.Json).
    implementation(libs.jackson.databind)
    // The distributions behind the statistical tests (spsp.analysis).
    implementation(libs.commons.math)
    // NSGA-II, SBX and polynomial mutation as Chicano et al. (2011) ran them (spsp.optimisation).
    // jmetal-algorithm holds NSGA-II and brings jmetal-core's operators.
    implementation(libs.jmetal.algorithm) {
        // Charts, Weka, fuzzy logic and the benchmark problems serve jMetal's examples, plots and
        // other algorithms, not NSGA-II: left out to keep the launcher small.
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
    // The tests read data/ from the repo root, as the launcher does when run from there.
    workingDir = rootDir
}
