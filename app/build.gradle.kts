plugins {
 jacoco
 id("com.google.devtools.ksp")
 id("com.google.dagger.hilt.android")
 id("org.jetbrains.kotlin.plugin.serialization")
 id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android { namespace = "com.app.walletiq"; compileSdk = 36
 defaultConfig { applicationId = "com.app.walletiq"; minSdk = 26; targetSdk = 35; versionCode = 4; versionName = "1.3"
  testInstrumentationRunner = "com.app.walletiq.TrackerTestRunner"
  }
 buildFeatures { compose = true }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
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
 implementation("androidx.navigation:navigation-compose:2.9.5")
 implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
 implementation("androidx.room:room-runtime:2.8.3")
 ksp("androidx.room:room-compiler:2.8.3")
 implementation("androidx.datastore:datastore-preferences:1.1.7")
 testImplementation("junit:junit:4.13.2")
 testImplementation("io.mockk:mockk:1.14.6")
 testImplementation("app.cash.turbine:turbine:1.2.1")
 testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
 androidTestImplementation("androidx.test:runner:1.7.0")
 androidTestImplementation("androidx.test.ext:junit:1.3.0")
 androidTestImplementation("com.google.dagger:hilt-android-testing:2.57.2")
 add("kspAndroidTest", "com.google.dagger:hilt-compiler:2.57.2")
 androidTestImplementation("androidx.room:room-testing:2.8.3")
 implementation(platform("androidx.compose:compose-bom:2024.12.01"))
 implementation("androidx.activity:activity-compose:1.13.1")
 implementation("androidx.fragment:fragment-ktx:1.9.2")
 implementation("androidx.biometric:biometric:1.1.0")
 implementation("androidx.compose.ui:ui")
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.foundation:foundation")
 implementation("androidx.compose.ui:ui-tooling-preview")
 debugImplementation("androidx.compose.ui:ui-tooling")
}
