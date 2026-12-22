plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

fun resolveGitMetadata(vararg args: String): String = runCatching {
    val execOutput = providers.exec {
        commandLine("git", *args)
        workingDir = rootProject.projectDir
        isIgnoreExitValue = true
    }
    if (execOutput.result.get().exitValue == 0) {
        execOutput.standardOutput.asText.get().trim()
    } else {
        ""
    }
}.getOrDefault("")

val resolvedGitCommitSha = providers.environmentVariable("GITHUB_SHA")
    .orNull
    ?.trim()
    ?.takeIf { it.matches(Regex("^[0-9a-fA-F]{7,40}$")) }
    ?: resolveGitMetadata("rev-parse", "HEAD")
        .takeIf { it.matches(Regex("^[0-9a-fA-F]{7,40}$")) }
        .orEmpty()
val resolvedGitCommitEpochSeconds = resolveGitMetadata("show", "-s", "--format=%ct", "HEAD")
    .toLongOrNull()
    ?: 0L
val resolvedGithubRunId = providers.environmentVariable("GITHUB_RUN_ID")
    .orNull
    ?.trim()
    ?.toLongOrNull()
    ?: 0L
val resolvedGithubRunNumber = providers.environmentVariable("GITHUB_RUN_NUMBER")
    .orNull
    ?.trim()
    ?.toIntOrNull()
    ?: 0
val resolvedGithubWorkflowFile = providers.environmentVariable("GITHUB_WORKFLOW_REF")
    .orNull
    ?.trim()
    ?.substringBefore('@')
    ?.substringAfterLast('/')
    ?.takeIf { it.matches(Regex("^[A-Za-z0-9._-]+\\.ya?ml$")) }
    .orEmpty()

android {
    namespace = "im.yunluo7.hikaria"
    compileSdk = 37

    defaultConfig {
        applicationId = "im.yunluo7.hikaria"
        minSdk = 31
        targetSdk = 37
        versionCode = 3
        versionName = "0.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GIT_COMMIT_SHA", "\"$resolvedGitCommitSha\"")
        buildConfigField("long", "GIT_COMMIT_EPOCH_SECONDS", "${resolvedGitCommitEpochSeconds}L")
        buildConfigField("long", "GITHUB_RUN_ID", "${resolvedGithubRunId}L")
        buildConfigField("int", "GITHUB_RUN_NUMBER", "$resolvedGithubRunNumber")
        buildConfigField("String", "GITHUB_WORKFLOW_FILE", "\"$resolvedGithubWorkflowFile\"")
    }

    signingConfigs {
        val keystorePath = providers.gradleProperty("hikaria.android.keystorePath")
            .orElse(providers.environmentVariable("ANDROID_KEYSTORE_PATH"))
            .orNull
            ?.trim()
            .orEmpty()
        val keystoreFile = keystorePath.takeIf { it.isNotEmpty() }?.let { file(it) }
        if (keystoreFile != null && keystoreFile.isFile) {
            create("release") {
                storeFile = keystoreFile
                storePassword = providers.gradleProperty("hikaria.android.keystorePassword")
                    .orElse(providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD"))
                    .orNull
                keyAlias = providers.gradleProperty("hikaria.android.keyAlias")
                    .orElse(providers.environmentVariable("ANDROID_KEY_ALIAS"))
                    .orNull
                keyPassword = providers.gradleProperty("hikaria.android.keyPassword")
                    .orElse(providers.environmentVariable("ANDROID_KEY_PASSWORD"))
                    .orNull
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Use configured release keystore when present, otherwise fall back to local debug keystore
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/INDEX.LIST",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
        }
    }

    sourceSets["main"].assets.srcDir(rootProject.file("shared/assets"))
}

composeCompiler {
    stabilityConfigurationFiles.add(layout.projectDirectory.file("compose_compiler_config.conf"))
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.miuix.ui.android)
    implementation(libs.miuix.icons.android)
    implementation(libs.miuix.preference.android)
    implementation(libs.miuix.blur.android)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.window)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil3.compose)
    implementation(libs.coil3.network.okhttp)
    implementation(libs.coil3.gif)
    implementation(libs.lottie.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.stream.webrtc.android)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
