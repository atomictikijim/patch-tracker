import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
}

// Release signing is driven by a gitignored keystore.properties at the repo root (see README /
// .gitignore). If it's absent (e.g. a fresh clone without the signing secrets), the release build
// simply goes unsigned rather than failing — only the machine holding the keystore can sign a
// distributable APK.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) load(FileInputStream(keystorePropertiesFile))
}

android {
    namespace = "com.prolocity.patchtracker"
    // compileSdk is intentionally ahead of targetSdk: AndroidX libraries require
    // compiling against newer APIs even though the app only opts in to Android 14 behavior.
    compileSdk = 35

    defaultConfig {
        applicationId = "com.prolocity.patchtracker"
        // minSdk 26 (Android 8.0) covers effectively all active devices while
        // targetSdk/compileSdk track Android 14, the OS this app is built for.
        minSdk = 26
        targetSdk = 34
        versionCode = 8
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                storeFile = rootProject.file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Bundle the repo-root FEATURES.md as an app asset so the in-app Help screens render the exact
    // same doc that CLAUDE.md requires be kept current with every functional change — one source of
    // truth, copied in at build time (see copyFeaturesDoc below) rather than a hand-maintained copy.
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/helpAssets"))
}

val copyFeaturesDoc by tasks.registering(Copy::class) {
    from(rootProject.file("FEATURES.md"))
    into(layout.buildDirectory.dir("generated/helpAssets"))
}

tasks.named("preBuild") { dependsOn(copyFeaturesDoc) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    kapt("androidx.room:room-compiler:$roomVersion")

    implementation("io.coil-kt:coil-compose:2.7.0")

    testImplementation("junit:junit:4.13.2")
    // The real org.json, so unit tests can assert on the JSON the app builds: Android's bundled
    // org.json is only stubbed in the JVM test classloader.
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
