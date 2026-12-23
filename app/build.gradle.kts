import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Load signing credentials from local.properties (never committed to git)
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) load(f.inputStream())
}

android {
    namespace = "com.hackerapps.c2k"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hackerapps.c2k"
        minSdk = 26
        targetSdk = 36
        versionCode = 37
        versionName = "1.4.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        // Only configured when keystore properties exist in local.properties.
        // F-Droid builds unsigned and applies their own signature.
        create("release") {
            val storeFile = localProps["storeFile"] as String?
            if (storeFile != null) {
                this.storeFile     = file(storeFile)
                this.storePassword = localProps["storePassword"] as String
                this.keyAlias      = localProps["keyAlias"] as String
                this.keyPassword   = localProps["keyPassword"] as String
            }
        }
    }

    flavorDimensions += "store"

    productFlavors {
        // STORE_URL opens the app's page in the store it came from, for "Rate C2K";
        // STORE_WEB_URL is the browser fallback when nothing handles STORE_URL.
        create("foss") {
            dimension = "store"
            buildConfigField("String", "STORE_URL", "\"https://f-droid.org/packages/com.hackerapps.c2k/\"")
            buildConfigField("String", "STORE_WEB_URL", "\"https://f-droid.org/packages/com.hackerapps.c2k/\"")
        }
        create("play") {
            dimension = "store"
            buildConfigField("String", "STORE_URL", "\"market://details?id=com.hackerapps.c2k\"")
            buildConfigField("String", "STORE_WEB_URL", "\"https://play.google.com/store/apps/details?id=com.hackerapps.c2k\"")
            if (localProps["storeFile"] != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    lint {
        // Every warning fails the check; reviewed exceptions live in lint.xml with their reasons.
        warningsAsErrors = true
        abortOnError = true
        checkDependencies = false
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions { jvmTarget = "21" }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }

    // The in-app language picker can choose any supported language, but Play installs only the
    // device's languages from a split bundle, so a picked language could show up untranslated.
    // Shipping every language in the base APK costs only a few hundred KB of strings.
    bundle {
        language { enableSplit = false }
    }

}

// ART baseline profile generation (assets/dexopt/baseline.prof(m)) is not reproducible:
// AGP's ArtProfile.kt iterates a HashMap<DexFile, DexFileData> without sorting when
// serializing some profile formats, so byte order can differ build-to-build even with
// otherwise identical output. Disabling it is the documented workaround —
// see https://gist.github.com/obfusk/61046e09cee352ae6dd109911534b12e
// Only F-Droid (foss flavor) needs reproducibility, so Play builds keep the
// profile for better startup performance.
tasks.configureEach {
    if (name.contains("ArtProfile") && !name.contains("Play")) {
        enabled = false
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// TranslationIntegrityTest reads the string files straight from disk; declaring them as inputs
// makes a strings-only change rerun the unit tests instead of reusing the last result.
tasks.withType<Test>().configureEach {
    inputs.files(fileTree("src/main/res") { include("values*/strings.xml") })
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("translations")
}

// MigrationTest builds each past database version from its exported schema JSON.
android.sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.activity.compose)
    implementation(libs.appcompat)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.datastore.preferences)
    // Play builds only: Health Connect isn't on F-Droid devices without Google's app, and F-Droid
    // builds stay free of it.
    "playImplementation"(libs.health.connect.client)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.screengrab)
    debugImplementation(libs.compose.ui.test.manifest)
}
