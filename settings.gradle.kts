import java.util.Properties

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://stream-io-repo.com") {
            content {
                includeGroup("io.getstream")
            }
        }
    }
}

fun hasConfiguredAndroidSdk(rootDir: File): Boolean {
    val envHome = System.getenv("ANDROID_HOME")?.trim().orEmpty()
    val envRoot = System.getenv("ANDROID_SDK_ROOT")?.trim().orEmpty()
    if (envHome.isNotEmpty() || envRoot.isNotEmpty()) {
        return true
    }
    val localPropsFile = File(rootDir, "local.properties")
    if (!localPropsFile.isFile) {
        return false
    }
    val props = Properties()
    localPropsFile.inputStream().use { props.load(it) }
    val sdkDir = props.getProperty("sdk.dir")?.trim().orEmpty()
    return sdkDir.isNotEmpty()
}

val desktopOnlyFlag = providers.gradleProperty("hikaria.desktopOnly")
    .map { it.equals("true", ignoreCase = true) }
    .getOrElse(false)
val includeAndroidFlag = providers.gradleProperty("hikaria.includeAndroid")
    .map { !it.equals("false", ignoreCase = true) }
    .getOrElse(true)

val includeAndroid = !desktopOnlyFlag && includeAndroidFlag && hasConfiguredAndroidSdk(rootDir)
gradle.extra["hikariaIncludeAndroid"] = includeAndroid

rootProject.name = "Hikaria"

include(":shared")
include(":desktopApp")
if (includeAndroid) {
    include(":androidApp")
}
