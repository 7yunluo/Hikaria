import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrains.compose)
}

group = "im.yunluo7.hikaria"
version = "1.1.0"

kotlin {
    jvmToolchain(25)
}

composeCompiler {
    stabilityConfigurationFiles.add(layout.projectDirectory.file("compose_compiler_config.conf"))
}

sourceSets["main"].resources.srcDir(rootProject.file("shared/assets"))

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

val desktopBuildInfoDir = layout.buildDirectory.dir("generated/source/buildInfo/kotlin")
val desktopAppVersion = version.toString()
val generateDesktopBuildInfo = tasks.register("generateDesktopBuildInfo") {
    inputs.property("versionName", desktopAppVersion)
    inputs.property("gitCommitSha", resolvedGitCommitSha)
    inputs.property("gitCommitEpochSeconds", resolvedGitCommitEpochSeconds)
    inputs.property("githubRunId", resolvedGithubRunId)
    inputs.property("githubRunNumber", resolvedGithubRunNumber)
    inputs.property("githubWorkflowFile", resolvedGithubWorkflowFile)
    outputs.dir(desktopBuildInfoDir)

    val outDirProvider = desktopBuildInfoDir
    val vName = desktopAppVersion
    val sha = resolvedGitCommitSha
    val commitEpoch = resolvedGitCommitEpochSeconds
    val runId = resolvedGithubRunId
    val runNum = resolvedGithubRunNumber
    val wfFile = resolvedGithubWorkflowFile

    doLast {
        val outDir = outDirProvider.get().asFile
        val pkgDir = outDir.resolve("im/yunluo7/hikaria")
        pkgDir.mkdirs()
        pkgDir.resolve("DesktopBuildInfo.kt").writeText(
            """
            // SPDX-FileCopyrightText: 2026 7yunluo
            // SPDX-License-Identifier: GPL-3.0-or-later

            package im.yunluo7.hikaria

            object DesktopBuildInfo {
                const val VERSION_NAME: String = "$vName"
                const val GIT_COMMIT_SHA: String = "$sha"
                const val GIT_COMMIT_EPOCH_SECONDS: Long = ${commitEpoch}L
                const val GITHUB_RUN_ID: Long = ${runId}L
                const val GITHUB_RUN_NUMBER: Int = $runNum
                const val GITHUB_WORKFLOW_FILE: String = "$wfFile"
            }
            """.trimIndent() + "\n",
            Charsets.UTF_8,
        )
    }
}

sourceSets["main"].kotlin.srcDir(generateDesktopBuildInfo)

val jdk25Metadata = javaToolchains.launcherFor {
    languageVersion.set(JavaLanguageVersion.of(25))
}.get().metadata

fun isAtLeastJdkVersion(actual: String, minVersion: List<Int>): Boolean {
    val numericPrefix = actual.takeWhile { it.isDigit() || it == '.' }
    val parsed = numericPrefix.split('.').filter { it.isNotEmpty() }.map { it.toInt() }
    if (parsed.isEmpty()) return false
    val len = maxOf(parsed.size, minVersion.size)
    for (i in 0 until len) {
        val a = parsed.getOrElse(i) { 0 }
        val b = minVersion.getOrElse(i) { 0 }
        if (a != b) return a > b
    }
    return true
}

val minPatchedJdk25 = listOf(25, 0, 5, 1)
if (!isAtLeastJdkVersion(jdk25Metadata.jvmVersion, minPatchedJdk25)) {
    throw GradleException(
        "JDK 25 >= 25.0.5.1 is required to mitigate CVE-2026-114938, " +
            "but found '${jdk25Metadata.jvmVersion}' at ${jdk25Metadata.installationPath.asFile.absolutePath}."
    )
}

val hostOs = System.getProperty("os.name").lowercase()
val isLinuxHost = hostOs.contains("linux") || hostOs.contains("nix")
val isMacHost = hostOs.contains("mac") || hostOs.contains("darwin")
val isWindowsHost = hostOs.contains("win")
val hostArch = System.getProperty("os.arch").lowercase()
val isArm64Host = hostArch.contains("aarch64") || hostArch.contains("arm64")
val webrtcNativeClassifier = when {
    isWindowsHost && isArm64Host -> "windows-aarch64"
    isWindowsHost -> "windows-x86_64"
    isMacHost && isArm64Host -> "macos-aarch64"
    isMacHost -> "macos-x86_64"
    isLinuxHost && isArm64Host -> "linux-aarch64"
    else -> "linux-x86_64"
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.animation)

    implementation(libs.miuix.ui.desktop)
    implementation(libs.miuix.blur.desktop)
    implementation(libs.kyant.backdrop)
    implementation(libs.miuix.icons.desktop)
    implementation(libs.miuix.preference.desktop)

    implementation(libs.coil3.compose)
    implementation(libs.coil3.network.okhttp)

    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.sqlite.jdbc)
    if (isLinuxHost) {
        implementation(libs.dbus.java.core)
        implementation(libs.dbus.java.transport.unixsocket)
    } else {
        compileOnly(libs.dbus.java.core)
        testImplementation(libs.dbus.java.core)
    }
    implementation(libs.jna)
    implementation(libs.jna.platform)
    implementation(libs.slf4j.nop)
    implementation(libs.webrtc.java)
    runtimeOnly("dev.onvoid.webrtc:webrtc-java:${libs.versions.webrtcJava.get()}:$webrtcNativeClassifier")

    testImplementation(libs.junit)
}

tasks.withType<Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = TestExceptionFormat.FULL
        showExceptions = true
        showCauses = true
        showStackTraces = true
    }
}

val buildMacOsNativeBridge = tasks.register<Exec>("buildMacOsNativeBridge") {
    onlyIf { isMacHost }
    inputs.file(project.file("native/macos/HikariaMacBridge.swift"))
    inputs.file(project.file("native/macos/HikariaMacBridge.h"))
    inputs.file(project.file("native/macos/build-dylib.sh"))
    outputs.file(project.file("packaging/app-resources/macos/libhikaria_macos.dylib"))
    commandLine("bash", project.file("native/macos/build-dylib.sh").absolutePath)
}

tasks.matching {
    it.name in setOf(
        "prepareAppResources",
        "run",
        "createDistributable",
        "createReleaseDistributable",
        "packageDmg",
        "packageReleaseDmg",
    )
}.configureEach {
    if (isMacHost) {
        dependsOn(buildMacOsNativeBridge)
    }
}

compose.desktop {
    application {
        mainClass = "im.yunluo7.hikaria.MainKt"
        javaHome = jdk25Metadata.installationPath.asFile.absolutePath
        jvmArgs += listOf(
            "-XX:MinHeapSize=16m",
            "-XX:InitialHeapSize=48m",
            "-Xmx512m",
            "-XX:+UseG1GC",
            "-XX:+UseCompactObjectHeaders",
            "-XX:+UseStringDeduplication",
            "-XX:MaxGCPauseMillis=20",
            "-XX:ParallelGCThreads=4",
            "-XX:ConcGCThreads=2",
            "-XX:MinHeapFreeRatio=15",
            "-XX:MaxHeapFreeRatio=30",
            "-XX:G1PeriodicGCInterval=60000",
            "-XX:+G1PeriodicGCInvokesConcurrent",
            "-XX:+ExplicitGCInvokesConcurrent",
            "-XX:SoftRefLRUPolicyMSPerMB=50",
            "-XX:ReservedCodeCacheSize=160m",
            "--enable-native-access=ALL-UNNAMED",
        )

        nativeDistributions {
            targetFormats(TargetFormat.AppImage, TargetFormat.Deb, TargetFormat.Exe, TargetFormat.Dmg)
            packageName = "Hikaria"
            packageVersion = "1.1.0"
            description = "Hikaria 琉光 Desktop"
            appResourcesRootDir.set(project.layout.projectDirectory.dir("packaging/app-resources"))
            val isLinuxBuildHost = System.getProperty("os.name").orEmpty().lowercase().contains("linux")
            val runtimeModules = buildList {
                add("java.sql")
                add("java.desktop")
                add("java.xml")
                add("java.logging")
                add("jdk.crypto.ec")
                if (isLinuxBuildHost) {
                    add("jdk.security.auth")
                    add("jdk.net")
                }
            }
            modules(*runtimeModules.toTypedArray())
            linux {
                iconFile.set(project.file("src/main/resources/icons/hikaria.png"))
            }
            windows {
                iconFile.set(project.file("src/main/resources/icons/hikaria.ico"))
                menuGroup = "Hikaria"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "7e5b4e1e-8c42-4f96-9c4f-7a5b3d89c101"
            }
            macOS {
                bundleID = "im.yunluo7.hikaria"
                dockName = "Hikaria 琉光"
                packageName = "Hikaria"
                // macOS jpackage requires CFBundleVersion/app-version major component >= 1
                packageVersion = "1.1.0"
                iconFile.set(project.file("src/main/resources/icons/hikaria.icns"))
                entitlementsFile.set(project.file("packaging/macos/entitlements.plist"))
                runtimeEntitlementsFile.set(project.file("packaging/macos/runtime-entitlements.plist"))
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key>
                        <string>Hikaria 需要访问您的麦克风以录制语音消息</string>
                        <key>NSRequiresAquaSystemAppearance</key>
                        <false/>
                        <key>LSApplicationCategoryType</key>
                        <string>public.app-category.social-networking</string>
                        <key>NSHighResolutionCapable</key>
                        <true/>
                    """.trimIndent()
                }
                val macSignIdentity = System.getenv("MACOS_SIGN_IDENTITY")?.takeIf { it.isNotBlank() }
                if (macSignIdentity != null) {
                    signing {
                        sign.set(true)
                        identity.set(macSignIdentity)
                    }
                    val appleId = System.getenv("APPLE_ID")?.takeIf { it.isNotBlank() }
                    val applePwd = System.getenv("APPLE_APP_SPECIFIC_PASSWORD")?.takeIf { it.isNotBlank() }
                    val teamId = System.getenv("APPLE_TEAM_ID")?.takeIf { it.isNotBlank() }
                    if (appleId != null && applePwd != null && teamId != null) {
                        notarization {
                            appleID.set(appleId)
                            password.set(applePwd)
                            teamID.set(teamId)
                        }
                    }
                }
            }
        }
    }
}
