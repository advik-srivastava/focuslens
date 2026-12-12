import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Signing details live outside the repository. See BUILD_INSTRUCTIONS.md.
val signing = Properties().apply {
    val path = providers.gradleProperty("focuslens.signing").orNull
    if (path != null && file(path).exists()) file(path).inputStream().use { load(it) }
}

android {
    namespace = "com.crazifiedstudios.focuslens"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.crazifiedstudios.focuslens"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
        buildConfigField("String", "UPDATE_REPO", "\"advik-srivastava/focuslens\"")
    }
    // Play Protect blocks apps that declare an accessibility service when they are opened from a browser
    // or chat app. Only the "shorts" edition declares one. Both are the same app with the same key.
    flavorDimensions += "edition"
    productFlavors {
        create("standard") { dimension = "edition"; isDefault = true; buildConfigField("boolean", "SHORTS", "false") }
        create("shorts") { dimension = "edition"; buildConfigField("boolean", "SHORTS", "true") }
    }
    signingConfigs {
        if (signing.isNotEmpty()) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests {
            isIncludeAndroidResources = true
            all { it.maxHeapSize = "2g"; it.systemProperty("focuslens.screens", layout.buildDirectory.dir("screens").get().asFile.path) }
        } }
    lint { abortOnError = true; checkReleaseBuilds = true }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle)
    implementation(libs.androidx.viewmodel)
    implementation(libs.androidx.navigation)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.work)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.work.testing)
    testImplementation(libs.compose.test)
    debugImplementation(libs.compose.test.manifest)
}
