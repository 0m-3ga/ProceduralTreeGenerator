plugins {
    `java-library`
}

java {
    // Same level as the app, which is set to Java 11 in app/build.gradle.kts
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

// This module has no code of its own. It compiles the engine from the desktop
// project's core module, so there is only one copy of it to keep up to date.
sourceSets["main"].java.srcDir("../../core/src/main/java")

// Android has no module system, so the module descriptor is left out
sourceSets["main"].java.exclude("**/module-info.java")