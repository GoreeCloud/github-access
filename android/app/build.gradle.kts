plugins {
 id("com.android.application")
 id("org.jetbrains.kotlin.plugin.compose")
}
android {
 namespace = "com.goreecloud.githubaccess"
 compileSdk { version = release(37) { minorApiLevel = 1 } }
 defaultConfig {
  applicationId = "com.goreecloud.githubaccess"
  minSdk = 26
  targetSdk = 35
  testInstrumentationRunner = "com.goreecloud.githubaccess.SessionStoreInstrumentation"
  versionCode = 15
  versionName = "0.2.1-dev"
 }
 compileOptions {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
 }
 buildFeatures { compose = true }
 buildTypes {
  // A second app beside the real one: every screen with made-up data, no network permission. For pictures only.
  create("preview") {
   initWith(getByName("debug"))
   applicationIdSuffix = ".preview"
   matchingFallbacks += "debug"
  }
 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
 implementation("androidx.activity:activity-compose:1.12.3")
 implementation("androidx.compose.ui:ui:1.13.0")
 implementation("androidx.compose.foundation:foundation:1.13.0")
 implementation("androidx.compose.material3:material3:1.5.0")
 testImplementation("junit:junit:4.13.2")
 // Tests only: android.jar has an empty stand-in for org.json.
 testImplementation("org.json:json:20250517")
}
