import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.kora.q7m4vx"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "1.0"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Read the CI-generated .env file. Prefer the modern publishable key,
    // while keeping compatibility with projects that still use the legacy anon key.
    val appEnv = Properties()
    val envFile = rootProject.file(".env")
    if (envFile.isFile) {
      envFile.inputStream().use { stream -> appEnv.load(stream) }
    }
    fun envValue(name: String): String =
      appEnv.getProperty(name, "").trim().removeSurrounding("\"")

    fun javaStringLiteral(value: String): String =
      "\"" + value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r") + "\""

    val supabasePublishableKey = envValue("SUPABASE_PUBLISHABLE_KEY")
    val supabaseAnonKey = envValue("SUPABASE_ANON_KEY")
    val supabaseClientKey = supabasePublishableKey.ifBlank { supabaseAnonKey }

    buildConfigField("String", "SUPABASE_URL", javaStringLiteral(envValue("SUPABASE_URL")))
    buildConfigField("String", "SUPABASE_CLIENT_KEY", javaStringLiteral(supabaseClientKey))
    buildConfigField("String", "APPWRITE_ENDPOINT", javaStringLiteral(envValue("APPWRITE_ENDPOINT")))
    buildConfigField("String", "APPWRITE_PROJECT_ID", javaStringLiteral(envValue("APPWRITE_PROJECT_ID")))
    buildConfigField("String", "APPWRITE_DATABASE_ID", javaStringLiteral(envValue("APPWRITE_DATABASE_ID")))
    buildConfigField("String", "APPWRITE_RECOVERY_URL", javaStringLiteral(envValue("APPWRITE_RECOVERY_URL")))
    buildConfigField("String", "APPWRITE_VERIFICATION_URL", javaStringLiteral(envValue("APPWRITE_VERIFICATION_URL")))
    buildConfigField("String", "FLUTTERWAVE_PUBLIC_KEY", javaStringLiteral(envValue("FLUTTERWAVE_PUBLIC_KEY")))
  }

  // Do not remove or modify these signingConfigs. They are necessary for building,
  // installing, and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.firebase.firestore)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.coroutines.play.services)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.moshi.kotlin.codegen)
}

// Keep the supplied Kora logo file untouched in app/src/kora_logo.png.
val generateKoraLogoRes by tasks.registering(Copy::class) {
  from(layout.projectDirectory.file("src/kora_logo.png"))
  into(layout.buildDirectory.dir("generated/res/koraLogo/drawable-nodpi"))
  rename { "kora_logo.png" }
}

android.sourceSets.getByName("main").res.srcDir(
  layout.buildDirectory.dir("generated/res/koraLogo").get().asFile
)

tasks.named("preBuild").configure {
  dependsOn(generateKoraLogoRes)
}
