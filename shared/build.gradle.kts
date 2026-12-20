import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

val includeAndroid = (gradle.extra["hikariaIncludeAndroid"] as? Boolean) ?: true

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.android.kmp.library) apply false
}

if (includeAndroid) {
    apply(plugin = libs.plugins.android.kmp.library.get().pluginId)
}

kotlin {
    jvmToolchain(25)

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    if (includeAndroid) {
        extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("androidLibrary") {
            namespace = "im.yunluo7.hikaria.shared"
            compileSdk = 37
            minSdk = 31

            withHostTestBuilder {
            }.configure {
            }

            compilations.configureEach {
                compileTaskProvider.configure {
                    compilerOptions {
                        jvmTarget.set(JvmTarget.JVM_21)
                    }
                }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
            api(libs.compose.animation)
            api(libs.kotlinx.coroutines.core)
            api(libs.okhttp)
            api("io.socket:socket.io-client:${libs.versions.socketio.get()}") {
                exclude(group = "org.json", module = "json")
            }
            api(libs.bouncycastle)
            implementation(libs.tinypinyin)
            implementation(libs.zxing.core)
            compileOnly(libs.org.json)
        }

        val desktopMain = getByName("desktopMain")
        desktopMain.dependencies {
            api(libs.org.json)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.junit)
            implementation(libs.org.json)
        }
    }
}
