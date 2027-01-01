import java.util.Properties

plugins {
    jacoco
    id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.parcelize")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
    id("com.google.firebase.appdistribution")
}
googleServices {
    missingGoogleServicesStrategy = com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy.WARN
}
val localProps = Properties()
val localPropsFile = rootProject.file("local.properties")
if (localPropsFile.exists()) {
    localPropsFile.inputStream().use { localProps.load(it) }
}
val distributionCredentials = localProps.getProperty("firebase.distribution.credentials")?.takeIf { it.isNotBlank() }
    ?: System.getenv("FIREBASE_DISTRIBUTION_CREDENTIALS")?.takeIf { it.isNotBlank() }
val distributionGroups = localProps.getProperty("firebase.distribution.groups")
    ?: System.getenv("FIREBASE_DISTRIBUTION_GROUPS") ?: "qa"
val distributionReleaseNotes = rootProject.file("distribution/release-notes.txt").path

// Signing configuration
val signingStoreFile = localProps.getProperty("walletatease.signing.storeFile")
    ?: System.getenv("WALLETATEASE_SIGNING_STORE_FILE")
val signingStorePassword = localProps.getProperty("walletatease.signing.storePassword")
    ?: System.getenv("WALLETATEASE_SIGNING_STORE_PASSWORD")
val signingKeyAlias = localProps.getProperty("walletatease.signing.keyAlias")
    ?: System.getenv("WALLETATEASE_SIGNING_KEY_ALIAS")
val signingKeyPassword = localProps.getProperty("walletatease.signing.keyPassword")
    ?: System.getenv("WALLETATEASE_SIGNING_KEY_PASSWORD")

// Version overrides
val overrideVersionCode = (project.findProperty("walletatease.versionCode") as String?)
    ?: System.getenv("WALLETATEASE_VERSION_CODE")
val overrideVersionName = (project.findProperty("walletatease.versionName") as String?)
    ?: System.getenv("WALLETATEASE_VERSION_NAME")
android {
    namespace = "com.sparkwave.walletatease";
    compileSdk = 36
    defaultConfig {
        applicationId = "com.sparkwave.walletatease"; minSdk = 26;
        targetSdk = 35; versionCode =
        overrideVersionCode?.toIntOrNull() ?: 4; versionName = overrideVersionName ?: "1.3"
        testInstrumentationRunner = "com.sparkwave.walletatease.TrackerTestRunner"
    }
    signingConfigs {
        if (signingStoreFile != null && signingStorePassword != null &&
            signingKeyAlias != null && signingKeyPassword != null &&
            file(signingStoreFile).exists()) {
            create("release") {
                storeFile = file(signingStoreFile)
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            configure<com.google.firebase.appdistribution.gradle.AppDistributionExtension> {
                artifactType = "APK"
                serviceCredentialsFile = distributionCredentials
                groups = distributionGroups
                releaseNotesFile = distributionReleaseNotes
            }
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            configure<com.google.firebase.appdistribution.gradle.AppDistributionExtension> {
                artifactType = "APK"
                serviceCredentialsFile = distributionCredentials
                groups = distributionGroups
                releaseNotesFile = distributionReleaseNotes
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            pickFirsts += setOf(
                "META-INF/LICENSE.md",
                "META-INF/LICENSE-notice.md"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17;
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // JVM unit tests have no AssetManager; expose the asset catalog on their classpath.
    sourceSets.getByName("test").resources.srcDir("src/main/assets")
    // androidTest needs schema files for migration tests
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}
jacoco { toolVersion = "0.8.14" }
ksp { arg("room.schemaLocation", file("schemas").absolutePath) }
dependencies {
    implementation("com.google.dagger:hilt-android:2.57.2")
    ksp("com.google.dagger:hilt-compiler:2.57.2")
    implementation("androidx.hilt:hilt-lifecycle-viewmodel-compose:1.3.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-process:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation(platform("com.google.firebase:firebase-bom:33.1.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-crashlytics")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("androidx.room:room-runtime:2.8.3")
    ksp("androidx.room:room-compiler:2.8.3")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.hilt:hilt-work:1.4.0")
    ksp("androidx.hilt:hilt-compiler:1.2.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("io.mockk:mockk:1.14.6")
    testImplementation("app.cash.turbine:turbine:1.2.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.work:work-testing:2.10.0")
    androidTestImplementation("io.mockk:mockk-android:1.14.6")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("com.google.dagger:hilt-android-testing:2.57.2")
    add("kspAndroidTest", "com.google.dagger:hilt-compiler:2.57.2")
    androidTestImplementation("androidx.room:room-testing:2.8.3")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.fragment:fragment-ktx:1.9.2")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.core:core-splashscreen:1.0.1")
}
