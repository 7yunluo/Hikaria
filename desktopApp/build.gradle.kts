import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    id("org.jetbrains.compose") version "1.12.0"
}

group = "im.yunluo7.hikaria"
version = "0.1.0"

kotlin {
    jvmToolchain(25)
}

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

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.foundation:foundation:1.12.0")
    implementation("org.jetbrains.compose.ui:ui:1.12.0")
    implementation("org.jetbrains.compose.animation:animation:1.12.0")

    implementation("top.yukonga.miuix.kmp:miuix-ui-desktop:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-blur-desktop:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-icons-desktop:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-preference-desktop:0.9.4")

    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.socket:socket.io-client:2.1.2") {
        exclude(group = "org.json", module = "json")
    }
    implementation("org.json:json:20240303")
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")
    implementation("org.xerial:sqlite-jdbc:3.49.1.0")
    if (isLinuxHost) {
        implementation("com.github.hypfvieh:dbus-java-core:5.1.1")
        implementation("com.github.hypfvieh:dbus-java-transport-native-unixsocket:5.1.1")
    } else {
        compileOnly("com.github.hypfvieh:dbus-java-core:5.1.1")
        testImplementation("com.github.hypfvieh:dbus-java-core:5.1.1")
    }
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("net.java.dev.jna:jna-platform:5.19.1")
    implementation("org.slf4j:slf4j-nop:2.0.16")

    testImplementation("junit:junit:4.13.2")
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
            "-Xms64m",
            "-Xmx512m",
            "-XX:+UseG1GC",
            "-XX:MinHeapFreeRatio=15",
            "-XX:MaxHeapFreeRatio=30",
            "-XX:G1PeriodicGCInterval=60000",
            "-XX:+G1PeriodicGCInvokesConcurrent",
        )

        nativeDistributions {
            targetFormats(TargetFormat.AppImage, TargetFormat.Deb, TargetFormat.Exe, TargetFormat.Dmg)
            packageName = "Hikaria"
            packageVersion = "0.1.0"
            description = "Hikaria 琉光 Desktop"
            appResourcesRootDir.set(project.layout.projectDirectory.dir("packaging/app-resources"))
            modules(
                "java.instrument",
                "java.naming",
                "java.sql",
                "java.desktop",
                "java.xml",
                "java.logging",
                "jdk.security.auth",
                "jdk.net",
                "jdk.unsupported",
                "jdk.crypto.ec",
            )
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
