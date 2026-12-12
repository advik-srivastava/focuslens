plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
// Optional: keep build output on a short path (Windows path limit). Set focuslens.buildDir in ~/.gradle/gradle.properties.
providers.gradleProperty("focuslens.buildDir").orNull?.let { base ->
    allprojects { layout.buildDirectory.set(file("$base/${if (path == ":") "root" else name}")) }
}
