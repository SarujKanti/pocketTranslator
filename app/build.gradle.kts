plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    id("kotlin-kapt")
}

// Gmail sign-in needs the Firebase file of the app's own Firebase project. Until it is added, the
// app builds without it: sign-in is turned off and the coins stay on the phone.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// The Play download packs (see settings.gradle.kts). In the Play Store build (the app bundle) they
// are downloaded when needed; a preview APK has no packs, so it carries their files inside.
val downloadPacks = rootProject.file("packs").listFiles()
    ?.filter { File(it, "build.gradle.kts").isFile }
    ?.sortedBy { it.name }
    .orEmpty()

android {
    namespace = "com.skd.dictionary"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.saruj.dictionary"
        minSdk = 24
        targetSdk = 36
        versionCode = 5
        versionName = "1.5.0"


        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The on-phone storyteller voice (sherpa-onnx) ships for ARM phones only
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            // Screen checks on emulators (old Android, Android TV) need x86 too: ./gradlew -PwithX86 ...
            if (project.hasProperty("withX86")) abiFilters += listOf("x86_64", "x86")
        }
    }

    packaging {
        jniLibs {
            // Keep the voice's libraries compressed inside the APK, so the download stays smaller
            useLegacyPackaging = true
        }
    }

    signingConfigs {
        // One fixed key for the preview builds, so a new preview installs over the old one and
        // Gmail sign-in knows the app (its SHA-1 is registered in Firebase). Not the Play Store key.
        getByName("debug") {
            storeFile = file("preview-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            // A preview installs next to the WordBloom from the Play Store instead of clashing with it
            // (Android refuses an app over one signed with another key: "App not installed").
            // A Firebase file that does not list the preview's id would fail the build, so with such
            // a file the app keeps the Play Store id, and Gmail sign-in works in it.
            val firebaseFile = file("google-services.json")
            if (!firebaseFile.exists() || firebaseFile.readText().contains("\"com.saruj.dictionary.preview\"")) {
                applicationIdSuffix = ".preview"
            }
            versionNameSuffix = "-preview"
        }
        release {
            // Play Store build: R8 strips unused code and resources, so the download is smaller and
            // the app starts faster. ./gradlew assembleRelease -PnoShrink builds it without, to compare.
            val shrink = !project.hasProperty("noShrink")
            isMinifyEnabled = shrink
            isShrinkResources = shrink
            // Only for checking a release build on an emulator: signed with the preview key
            if (project.hasProperty("signWithPreview")) signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    assetPacks += downloadPacks.map { ":${it.name}" }
    sourceSets.getByName("debug").assets.srcDirs(*downloadPacks.map { File(it, "src/main/assets") }.toTypedArray())

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
}


// Each preview built on GitHub gets a higher version number than the one before (1000 + the run
// number), so a phone always takes it as an update of the preview already installed. The Play
// Store build keeps the versionCode set above.
androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        if (run != null) variant.outputs.forEach { it.versionCode.set(1000 + run) }
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    // Newer emoji (coin, superhero, kite...) as pictures on old Android, which lacks them
    implementation(libs.androidx.emoji2.bundled)
    implementation(libs.material)
    // Downloads the stories and rhymes of a class from Google Play when it is opened
    implementation(libs.play.asset.delivery)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    dependencies {

        // Lifecycle (MVVM)
        implementation ("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6")
        implementation ("androidx.lifecycle:lifecycle-livedata-ktx:2.8.6")

        // ML Kit Translation (core feature)
        implementation ("com.google.mlkit:translate:17.0.3")

        // Coroutines
        implementation ("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

        // RecyclerView (for language list later)
        implementation ("androidx.recyclerview:recyclerview:1.3.2")

        implementation ("com.squareup.retrofit2:retrofit:2.11.0")
        implementation ("com.squareup.retrofit2:converter-gson:2.11.0")

        // Gmail sign-in (Google's account picker) and the coins kept with the account
        implementation ("androidx.credentials:credentials:1.3.0")
        implementation ("androidx.credentials:credentials-play-services-auth:1.3.0")
        implementation ("com.google.android.libraries.identity.googleid:googleid:1.1.1")
        implementation (platform("com.google.firebase:firebase-bom:33.7.0"))
        implementation ("com.google.firebase:firebase-auth")
        implementation ("com.google.firebase:firebase-firestore")
    }

}