import javax.inject.Inject

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The songs live in content/, next to the tools that make them. Only what the app reads is packed.
abstract class PackContent @Inject constructor(private val files: FileSystemOperations) : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val content: ConfigurableFileCollection
    @get:OutputDirectory abstract val packed: DirectoryProperty
    @TaskAction fun pack() { files.sync { from(content.asFileTree); into(packed) } }
}
val packContent = tasks.register<PackContent>("packContent") {
    content.from(fileTree(rootProject.file("content")) { include("catalog.json", "lessons.json", "CREDITS.md", "songs/*.json") })
}
androidComponents.onVariants { it.sources.assets?.addGeneratedSourceDirectory(packContent, PackContent::packed) }

// Robolectric would download Android itself during the tests, with no cache or retry. Gradle has both.
// As Robolectric 4.14.1 names them: the version in the tests' @Config, and its newest, which it always loads.
val testAndroid = listOf("14-robolectric-10818077-i7", "15-robolectric-12650502-i7").map {
    configurations.detachedConfiguration(dependencies.create("org.robolectric:android-all-instrumented:$it")).apply { isTransitive = false }
}
val copyTestAndroid = tasks.register<Sync>("copyTestAndroid") { from(testAndroid); into(layout.buildDirectory.dir("test-android")) }

android {
    namespace = "com.nahueltaibo.pianoteacher"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.nahueltaibo.pianoteacher"
        minSdk = 26
        targetSdk = 36
        // The release workflow passes both.
        versionCode = providers.gradleProperty("versionCode").orNull?.toInt() ?: 2
        versionName = providers.gradleProperty("versionName").orNull ?: "1.0.1"
    }
    signingConfigs {
        // One key for every build, so a new version installs over the old one and keeps everyone's progress.
        val key = rootProject.file("debug.keystore")
        if (key.exists()) getByName("debug") {
            storeFile = key
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Proves to Google Play who uploads. Play then signs with the key above.
        System.getenv("UPLOAD_KEYSTORE")?.let {
            create("upload") {
                storeFile = file(it)
                storePassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
            }
        }
    }
    // The same app from two places, so either can update the other. Only the GitHub one updates itself.
    flavorDimensions += "store"
    productFlavors {
        create("github") {
            isDefault = true
            val feed = providers.gradleProperty("updateFeed").orNull ?: "https://api.github.com/repos/nahueltaibo/piano-teacher/releases/latest"
            buildConfigField("String", "UPDATE_FEED", "\"$feed\"")
            signingConfig = signingConfigs.getByName("debug")
        }
        create("play") { signingConfig = signingConfigs.findByName("upload") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.maxHeapSize = "3g"
            it.maxParallelForks = 2
            it.dependsOn(copyTestAndroid)
            it.systemProperty("robolectric.offline", "true")
            it.systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("test-android").get().asFile.path)
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.systemProperty("shots", project.findProperty("shots") ?: "")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
