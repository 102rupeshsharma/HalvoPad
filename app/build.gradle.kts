plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.halvopad.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.halvopad.app"
        minSdk = 28 // BluetoothHidDevice does not exist below Android 9.
        targetSdk = 37
        versionCode = 3
        versionName = "1.0.1"
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        // View tests (Robolectric) need the app's resources.
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}

// Builds the APK and copies it to download/Halvopad.apk: the file the README's Download link
// points to. Run after every change that should reach the download:  gradlew updateDownload
tasks.register<Copy>("updateDownload") {
    group = "distribution"
    description = "Builds the debug APK and copies it to download/Halvopad.apk."
    dependsOn("assembleDebug")
    from(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))
    into(rootProject.layout.projectDirectory.dir("download"))
    rename { "Halvopad.apk" }
}
