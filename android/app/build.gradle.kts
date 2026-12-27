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
  versionCode = 20
  versionName = "0.4.0-dev"
  // The GoreeCloud Identity that people of this build use: gradle -PidentityHost=identity.example.org. Without one, the app asks for the address.
  buildConfigField("String", "IDENTITY_HOST", "\"" + providers.gradleProperty("identityHost").getOrElse("").also { require(it.isEmpty() || Regex("[a-z0-9.-]{4,253}").matches(it)) } + "\"")
 }
 compileOptions {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
 }
 buildFeatures { compose = true; buildConfig = true }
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
 // Opens the sign-in page in the phone's own browser.
 implementation("androidx.browser:browser:1.10.0")
 // OpenID Connect and signature checks, Apache-2.0.
 implementation("com.nimbusds:oauth2-oidc-sdk:11.39.1")
 testImplementation("junit:junit:4.13.2")
 // Tests only: android.jar has an empty stand-in for org.json.
 testImplementation("org.json:json:20250517")
}
