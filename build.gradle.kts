plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.jetbrains.compose) apply false
}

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
val gradleJvmVersion = System.getProperty("java.version").orEmpty()
if (!isAtLeastJdkVersion(gradleJvmVersion, minPatchedJdk25)) {
    throw GradleException(
        "JDK 25 >= 25.0.5.1 is required to run Hikaria builds (CVE-2026-114938), " +
            "but Gradle is running on '$gradleJvmVersion' (${System.getProperty("java.home")})."
    )
}
