import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.HasHostTestsBuilder
import com.android.build.api.variant.HostTestBuilder
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "com.logicfolio.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.logicfolio.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "1.1.0"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
    }

    bundle {
        language {
            // Switching languages must work offline after installation.
            enableSplit = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("profileable") {
            initWith(getByName("release"))
            isDebuggable = false
            isProfileable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            proguardFile("proguard-profileable.pro")
        }
        create("fast") {
            initWith(getByName("release"))
            isDebuggable = false
            isProfileable = true
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/versions/9/previous-compilation-data.bin",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        val checker = rootProject.layout.projectDirectory.file("tools/ci/check_layers.py")
        tasks.register<Exec>("verifyReleaseManifest") {
            group = "verification"
            description = "Checks the merged release manifest for network permissions."
            inputs.files(checker, manifest)
            commandLine("python3", checker.asFile, "--merged-manifest")
            argumentProviders.add(CommandLineArgumentProvider { listOf(manifest.get().asFile.path) })
        }
    }

    beforeVariants { variantBuilder ->
        if (variantBuilder.buildType != "debug") {
            (variantBuilder as? HasHostTestsBuilder)
                ?.hostTests?.get(HostTestBuilder.UNIT_TEST_TYPE)
                ?.enable = false
        }
    }
}

composeCompiler {
    val enableMetrics = providers.gradleProperty("composeMetrics")
        .map { it.equals("true", ignoreCase = true) }
        .getOrElse(false)
    if (enableMetrics) {
        metricsDestination.set(layout.buildDirectory.dir("compose-metrics"))
        reportsDestination.set(layout.buildDirectory.dir("compose-reports"))
    }
    stabilityConfigurationFiles.add(
        rootProject.layout.projectDirectory.file("compose_compiler_config.conf"),
    )
}

dependencies {
    implementation(project(":engine"))
    implementation(project(":core:showcase-api"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.ripple)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
