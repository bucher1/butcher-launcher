import com.github.gradle.node.pnpm.task.PnpmTask

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.node.gradle)
    alias(libs.plugins.spotless)
}

node {
    download = true
    version = "26.14.0"
    distBaseUrl = null
    pnpmVersion = "12.26.0"
    nodeProjectDir = file("../webmap")
}

val buildWebMap =
    tasks.register<PnpmTask>("buildWebMap") {
        dependsOn(tasks.named("pnpmInstall"))
        pnpmCommand.set(listOf("run", "build"))
        inputs.dir("../webmap/src")
        inputs.dir("../webmap/scripts")
        inputs.files(
            "../webmap/index.html",
            "../webmap/no-let.js",
            "../webmap/package.json",
            "../webmap/pnpm-lock.yaml",
            "../webmap/pnpm-workspace.yaml",
            "../webmap/tsconfig.json",
            "../webmap/vite.config.ts",
        )
        outputs.dir("../webmap/dist")
    }

tasks.named("preBuild") {
    dependsOn(buildWebMap)
}

val releaseKeystorePath: String? = System.getenv("RELEASE_KEYSTORE_PATH")

spotless {
    val ktlintVersion = libs.versions.ktlint.get()
    val composeRulesVersion = libs.versions.ktlintComposeRules.get()
    kotlin {
        target("src/**/*.kt")
        targetExclude("**/build/**")
        ktlint(ktlintVersion)
            .customRuleSets(
                listOf("io.nlopez.compose.rules:ktlint:$composeRulesVersion"),
            ).editorConfigOverride(
                mapOf(
                    "compose_allowed_composition_locals" to
                        "LocalButcherDarkTheme,LocalButcherThemeSpec,LocalButcherFontFamily,LocalButcherGlassConfig",
                ),
            )
    }
}

android {
    namespace = "com.butcher.launcher"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.butcher.launcher"
        minSdk = 33
        targetSdk = 36

        val versionCodeEnv = System.getenv("VERSION_CODE")
        versionCode =
            versionCodeEnv?.let {
                it.toIntOrNull() ?: error("VERSION_CODE is set but not a valid integer: \"$it\"")
            } ?: 42
        versionName = System.getenv("VERSION_NAME") ?: "0.4.6-beta"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "WEATHER_BASE_URL", "\"https://api.met.no/\"")
        buildConfigField("String", "MAP_TILE_HOST", "\"https://tiles.openfreemap.org\"")
        buildConfigField("String", "MAP_TERRAIN_TILEJSON_URL", "\"https://tiles.mapterhorn.com/tilejson.json\"")
    }

    signingConfigs {
        val debugKeystore = file("butcher-debug.keystore")
        if (debugKeystore.exists()) {
            getByName("debug") {
                storeFile = debugKeystore
                storePassword = "android"
                keyAlias = "butcherdebug"
                keyPassword = "android"
            }
        }
        releaseKeystorePath?.let { keystorePath ->
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            isMinifyEnabled = false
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

    sourceSets {
        getByName("main") {
            assets.directories.add(rootProject.file("webmap/dist").path)
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    lint {
        ignoreTestSources = true
        warningsAsErrors = true
        informational += setOf("OldTargetApi", "AndroidGradlePluginVersion", "NewerVersionAvailable")
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.material)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.webkit)
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.composables.icons.lucide)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.androidx.test.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}
