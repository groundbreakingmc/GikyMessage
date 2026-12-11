plugins {
    id("java")
    id("maven-publish")
}

group = "com.github.groundbreakingmc"
version = "1.0.0-rc.2"

repositories {
    mavenCentral()
}

// The benchmarks behind the numbers in README.md; ./gradlew jmh runs them. They are not part of
// the build or the jar.
val jmh: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

dependencies {
    compileOnly(libs.adventure.api)
    compileOnly(libs.annotations)
    testImplementation(libs.adventure.api)
    testImplementation(libs.adventure.minimessage)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    "jmhImplementation"(libs.adventure.api)
    "jmhImplementation"(libs.adventure.minimessage)
    "jmhImplementation"(libs.jmh.core)
    "jmhAnnotationProcessor"(libs.jmh.generator)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)

    withSourcesJar()
    withJavadocJar()
}

tasks.test {
    useJUnitPlatform()
}

tasks.register<JavaExec>("jmh") {
    description = "Runs the benchmarks of README.md; pass JMH options with --args."
    classpath = jmh.runtimeClasspath
    mainClass = "org.openjdk.jmh.Main"
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
        }
    }

    repositories {
        mavenLocal()
    }
}
