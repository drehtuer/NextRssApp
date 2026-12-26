import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    jacoco
}

android {
    namespace = "de.drehtuer.nextrss"
    // Compose foundation 1.13 needs the 37.1 APIs or later; minSdk and targetSdk stay at 37.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "de.drehtuer.nextrss"
        minSdk = 37
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "REPOSITORY_URL", "\"https://github.com/drehtuer/NextRssApp\"")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The signing keys all apps share: "Android signing keys" in https://github.com/drehtuer/ansible-github. They are
    // read from the environment, so that they never enter the repository. Without them, the release build is unsigned
    // and the debug build has the key of the machine. See "Release build" in README.adoc.
    signingConfigs {
        for (key in listOf("debug", "release")) {
            val prefix = "ANDROID_${key.uppercase()}"
            val keystore = providers.environmentVariable("${prefix}_KEYSTORE_FILE").orNull
            if (keystore.isNullOrEmpty()) continue
            maybeCreate(key).apply {
                val password = providers.environmentVariable("${prefix}_KEYSTORE_PASSWORD").get()
                storeFile = rootProject.file(keystore)
                storePassword = password
                keyAlias = providers.environmentVariable("${prefix}_KEY_ALIAS").get()
                // A PKCS12 keystore has one password for the store and its keys.
                keyPassword = password
            }
        }
    }

    buildTypes {
        debug {
            enableUnitTestCoverage = true
        }
        release {
            signingConfig = signingConfigs.findByName("release")
        }
    }

    testCoverage {
        jacocoVersion = libs.versions.jacoco.get()
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
    }
}

/** Copies the repository's LICENSE into the app's assets, for the Licenses screen (app-settings "License information"). */
abstract class LicenseAssetTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val license: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun copy() {
        license.get().asFile.copyTo(outputDirectory.file("LICENSE").get().asFile, overwrite = true)
    }
}

val licenseAsset = tasks.register<LicenseAssetTask>("licenseAsset") {
    license = rootProject.layout.projectDirectory.file("LICENSE")
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(licenseAsset, LicenseAssetTask::outputDirectory)
    }
}

// `-PwriteWidgetPreview` makes WidgetPreviewImageTest redraw the picker's preview images in src/main/res instead of
// comparing against them: ./gradlew :app:testDebugUnitTest --tests '*WidgetPreviewImageTest' -PwriteWidgetPreview
val widgetPreviewResDir = providers.gradleProperty("writeWidgetPreview")
    .map { layout.projectDirectory.dir("src/main/res").asFile.absolutePath }

// Robolectric loads classes without a code source; JaCoCo skips those unless told otherwise.
tasks.withType<Test>().configureEach {
    widgetPreviewResDir.orNull?.let { systemProperty("nextrss.widgetPreview.resDir", it) }
    // Robolectric reads FileDescriptor internals through SharedSecrets, which Java 21 blocks by default.
    jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED")
    configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":nextcloud"))
    implementation(project(":data"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.work.runtime)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(testFixtures(project(":domain")))
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.runner)
    testImplementation(libs.androidx.test.espresso.core)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.work.testing)
    testImplementation(libs.glance.appwidget.testing)
    testImplementation(libs.room.runtime)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.espresso.core)
}
