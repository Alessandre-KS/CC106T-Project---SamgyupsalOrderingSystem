plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example.samgyupsalorderingsystem"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.samgyupsalorderingsystem"
        minSdk = 24
        targetSdk = 34
        versionCode = 9
        versionName = "1.0.8"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}

val copyNamedDebugApk = tasks.register("copyNamedDebugApk") {
    val sourceApk = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk")
    val targetApk = layout.buildDirectory.file(
        "outputs/apk/debug/SamgyupsalOrderingSystem-v${android.defaultConfig.versionName}.apk"
    )
    inputs.file(sourceApk)
    outputs.file(targetApk)
    doLast {
        sourceApk.get().asFile.copyTo(targetApk.get().asFile, overwrite = true)
    }
}

tasks.matching { it.name == "assembleDebug" }.configureEach {
    finalizedBy(copyNamedDebugApk)
}