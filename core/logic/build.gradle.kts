import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure JVM: client logic ported from the web (tool runs, labels, separators...).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    api(project(":core:protocol"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
}
