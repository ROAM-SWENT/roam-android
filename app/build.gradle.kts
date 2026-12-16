// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
import java.io.FileInputStream
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.kotlinCompose)
  alias(libs.plugins.ktfmt)
  alias(libs.plugins.sonar)
  alias(libs.plugins.gms)
  id("jacoco")
}

android {
  namespace = "com.github.roamswent.roam"
  compileSdk = 37

  // Load the API key from local.properties
  val localProperties = Properties()
  val localPropertiesFile = rootProject.file("local.properties")
  if (localPropertiesFile.exists()) {
    localProperties.load(FileInputStream(localPropertiesFile))
  }

  defaultConfig {
    applicationId = "com.github.roamswent.roam"
    minSdk = 29
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    vectorDrawables { useSupportLibrary = true }
    manifestPlaceholders["MAPS_API_KEY"] = localProperties.getProperty("MAPS_API_KEY", "")
  }

  // Shared, committed debug keystore so every build (local or CI) is signed with the
  // same key. Without this, each CI run gets a fresh random debug key, so its SHA-1
  // is never registered in Firebase and Google Sign-In fails on the built APK.
  signingConfigs {
    getByName("debug") {
      storeFile = file("debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      manifestPlaceholders["allowCleartextTraffic"] = "false"
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(
          getDefaultProguardFile("proguard-android-optimize.txt"),
          "proguard-rules.pro",
      )
    }

    debug {
      manifestPlaceholders["allowCleartextTraffic"] = "true"
      enableUnitTestCoverage = true
      enableAndroidTestCoverage = true
      signingConfig = signingConfigs.getByName("debug")
    }
  }

  testCoverage { jacocoVersion = "0.8.11" }

  buildFeatures { compose = true }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }

  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }

  // Robolectric needs to be run only in debug. But its tests are placed in the shared source set
  // (test)
  // The next lines transfers the src/test/* from shared to the testDebug one
  //
  // This prevent errors from occurring during unit tests
  sourceSets.getByName("testDebug") {
    val test = sourceSets.getByName("test")

    java.directories.clear()
    java.directories.addAll(test.java.directories)
    res.directories.clear()
    res.directories.addAll(test.res.directories)
    resources.directories.clear()
    resources.directories.addAll(test.resources.directories)
  }

  sourceSets.getByName("test") {
    java.directories.clear()
    res.directories.clear()
    resources.directories.clear()
  }
}

// With AGP 9+ the JVM target is set outside the Android block.
kotlin {
  compilerOptions {
    jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
    jvmTarget.set(JvmTarget.JVM_17)
  }
}

sonar {
  properties {
    property("sonar.projectKey", "ROAM-SWENT_roam-android")
    property("sonar.projectName", "roam-android")
    property("sonar.organization", "roam-swent")
    property("sonar.host.url", "https://sonarcloud.io")
    // Comma-separated paths to the various directories containing the *.xml JUnit report files.
    // Each path may be absolute or relative to the project base directory.
    property(
        "sonar.junit.reportPaths",
        "${project.layout.buildDirectory.get()}/test-results/testDebugUnitTest/," +
            "${project.layout.buildDirectory.get()}/outputs/androidTest-results/connected/debug/",
    )
    // Paths to xml files with Android Lint issues. If the main flavor is changed, this file will
    // have to be changed too.
    property(
        "sonar.androidLint.reportPaths",
        "${project.layout.buildDirectory.get()}/reports/lint-results-debug.xml",
    )
    // Paths to JaCoCo XML coverage report files.
    property(
        "sonar.coverage.jacoco.xmlReportPaths",
        "${project.layout.buildDirectory.get()}/reports/jacoco/jacocoTestReport/jacocoTestReport.xml",
    )
    property(
        "sonar.coverage.exclusions",
        "src/main/java/com/github/roamswent/roam/ui/camera/CameraXEngine.kt",
    )
  }
}

// Kaspresso pulls espresso-contrib, whose accessibility test framework brings the old
// protobuf-lite 3.0.1. In the test APK its GeneratedMessageLite shadows the protobuf-javalite
// Firestore needs, so the test process crashes (NoSuchMethodError) as soon as Firestore starts.
configurations
    .matching { it.name.contains("AndroidTest") }
    .configureEach { exclude(group = "com.google.protobuf", module = "protobuf-lite") }

// When a library is used both by robolectric and connected tests, use this function
fun DependencyHandlerScope.globalTestImplementation(dep: Any) {
  androidTestImplementation(dep)
  testImplementation(dep)
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.exifinterface)
  implementation(libs.androidx.appcompat)
  implementation(libs.material)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.commons.text)

  // Firebase: AI Logic for Gemini, App Check for attestation
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.ai)
  implementation(libs.firebase.functions)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.messaging)
  implementation(libs.firebase.installations)
  implementation(libs.guava)
  implementation(libs.kotlinx.coroutines.play.services)
  debugImplementation(libs.firebase.appcheck.debug)
  implementation(libs.firebase.appcheck.playintegrity)

  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(platform(libs.compose.bom))
  testImplementation(libs.junit)
  globalTestImplementation(libs.androidx.junit)
  globalTestImplementation(libs.androidx.espresso.core)

  // ---------- Firebase Authentication ----------
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.auth)

  // ---------- Location ----------
  implementation(libs.play.services.location)
  implementation(libs.maps.compose)

  // ---------- Google Sign-In / Credential Manager ----------
  implementation(libs.credentials)
  implementation(libs.credentials.play.services.auth)
  implementation(libs.googleid)

  // ------------- Jetpack Compose ------------------
  val composeBom = platform(libs.compose.bom)
  implementation(composeBom)
  globalTestImplementation(composeBom)

  implementation(libs.compose.ui)
  implementation(libs.compose.ui.graphics)
  // Material Design 3
  implementation(libs.compose.icons.extended)
  implementation(libs.compose.material3)
  implementation(libs.coil.compose)
  // Integration with activities
  implementation(libs.compose.activity)
  // Integration with ViewModels
  implementation(libs.compose.viewmodel)
  implementation(libs.androidx.navigation.compose)
  // Android Studio Preview support
  implementation(libs.compose.preview)
  debugImplementation(libs.compose.tooling)
  // UI Tests
  globalTestImplementation(libs.compose.test.junit)
  debugImplementation(libs.compose.test.manifest)

  // --------- Kaspresso test framework ----------
  globalTestImplementation(libs.kaspresso)
  globalTestImplementation(libs.kaspresso.compose)

  // ----------       Robolectric     ------------
  testImplementation(libs.robolectric)
  testImplementation(libs.mockk)

  // ---------- Unit Testing ----------
  testImplementation(libs.mockito.core)
  testImplementation(libs.mockito.kotlin)
  testImplementation(libs.kotlinx.coroutines.test)
}

// Robolectric downloads its android-all jars from Maven Central while the tests run, many
// test classes at once and without retries, which made CI fail at random
// (MavenArtifactFetcher IOException). Gradle fetches them instead, with its own cache and
// retries, and Robolectric reads them from a local directory and never goes online.
// One configuration per SDK: in a single one, Gradle would keep only the newest version of
// android-all-instrumented.
val robolectricSdk34: Configuration by configurations.creating {
  isTransitive = false
  isCanBeConsumed = false
}
val robolectricSdk32: Configuration by configurations.creating {
  isTransitive = false
  isCanBeConsumed = false
}

dependencies {
  robolectricSdk34(libs.robolectric.android.all.sdk34)
  robolectricSdk32(libs.robolectric.android.all.sdk32)
}

// Espresso pulls in protobuf-lite 3.0.1, which clashes with the protobuf Firestore uses and
// crashes the Firestore emulator tests with a NoSuchMethodError in the test APK.
configurations.named("androidTestImplementation") {
  exclude(group = "com.google.protobuf", module = "protobuf-lite")
}

val robolectricJarsDir = layout.buildDirectory.dir("robolectric-jars")

val prefetchRobolectricJars by
    tasks.registering(Sync::class) {
      from(robolectricSdk34, robolectricSdk32)
      into(robolectricJarsDir)
    }

tasks.withType<Test> {
  // Every test class shares one JVM, and the Robolectric and Compose tests retain about 500 MB by
  // the end of the run. Gradle's default 512 MB made tests that allocate large bitmaps fail at
  // random with OutOfMemoryError.
  maxHeapSize = "2g"

  // Configure Jacoco for each tests
  configure<JacocoTaskExtension> {
    isIncludeNoLocationClasses = true
    excludes = listOf("jdk.internal.*")
  }

  dependsOn(prefetchRobolectricJars)
  systemProperty("robolectric.dependency.dir", robolectricJarsDir.get().asFile.absolutePath)
}

tasks.register("jacocoTestReport", JacocoReport::class) {
  mustRunAfter("testDebugUnitTest", "connectedDebugAndroidTest")

  reports {
    xml.required = true
    html.required = true
  }

  val fileFilter =
      listOf(
          "**/R.class",
          "**/R$*.class",
          "**/BuildConfig.*",
          "**/Manifest*.*",
          "**/*Test*.*",
          "android/**/*.*",
      )

  val debugTree =
      fileTree(
          tasks
              .named<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>("compileDebugKotlin")
              .get()
              .destinationDirectory,
      ) {
        exclude(fileFilter)
      }

  val mainSrc = "${project.layout.projectDirectory}/src/main/java"
  sourceDirectories.setFrom(files(mainSrc))
  classDirectories.setFrom(files(debugTree))
  executionData.setFrom(
      fileTree(project.layout.buildDirectory.get()) {
        include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec")
        include("outputs/code_coverage/debugAndroidTest/connected/*/coverage.ec")
      }
  )
}
