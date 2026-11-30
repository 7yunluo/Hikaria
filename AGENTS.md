# Hikaria Monorepo Guidelines (`AGENTS.md`)

## Overview

`Hikaria` is the unified Kotlin + Compose Multiplatform monorepo for both the **Android** and **Desktop** Hikaria clients.

```text
Hikaria/
├── gradle/
│   └── libs.versions.toml        # Centralized versions & plugins
├── shared/                       # KMP module (commonMain, desktopMain, commonTest)
├── androidApp/                   # Android application (AGP 9.5.1, API 31–37, Java 21 bytecode)
├── desktopApp/                   # Compose Desktop app + native macOS/Win/Linux packaging
├── docs/                         # Architecture & platform adaptation docs
├── .github/workflows/            # build-android.yml, build-macos.yml, build-windows.yml, ci-test.yml
├── build.gradle.kts              # Enforces JDK 25 (>= 25.0.5.1, CVE-2026-114938)
└── settings.gradle.kts           # Conditionally includes :androidApp when Android SDK is configured
```

## Environment & Toolchain Rules

1. **JDK 25 Required (`>= 25.0.5.1`)**:
   - The root `build.gradle.kts` rejects any Gradle JVM older than `25.0.5.1` (CVE-2026-114938 mitigation).
   - On machines where the default `java` on `PATH` is older (e.g., Zulu 21), always invoke Gradle with `JAVA_HOME=/usr/lib/jvm/zulu-25` (do not commit machine-local `org.gradle.java.home` paths into tracked `gradle.properties`).
2. **Bytecode Targets**:
   - `:shared` (`desktop` & `androidLibrary` targets) and `:androidApp` compile to **Java 21** bytecode (`minSdk = 31`, `compileSdk = 37`, `targetSdk = 37`).
   - `:desktopApp` uses `jvmToolchain(25)` and bundles a JDK 25 runtime via `jpackage`.
3. **Conditional Android Inclusion (`-Phikaria.desktopOnly=true`)**:
   - `settings.gradle.kts` checks `-Phikaria.desktopOnly=true`, `-Phikaria.includeAndroid=false`, `ANDROID_HOME` / `ANDROID_SDK_ROOT`, and root `local.properties` (`sdk.dir`).
   - When Android is disabled (`hikariaIncludeAndroid = false`), `:androidApp` is excluded and `:shared` skips applying `com.android.kotlin.multiplatform.library` so pure desktop CI/dev environments work without an Android SDK.
   - `local.properties` is gitignored at the repository root.

## Module Boundaries & Conventions

- **`:shared` (`im.yunluo7.hikaria.*`)**:
  - Uses `org.jetbrains.kotlin.multiplatform`, `org.jetbrains.compose`, `org.jetbrains.kotlin.plugin.compose`, and (when Android is enabled) `com.android.kotlin.multiplatform.library` (AGP 9 KMP library plugin).
  - Contains `model/ChatModels.kt`, all protocol/formatter/policy/WebAPI clients under `protocol/`, shared data models/policies under `data/` (`BridgeHealthClient`, `CacheModels`, `ChatMessageWindow`, `StickerSyncEngine`), shared Compose UI primitives (`ChatBubbleShape`, `MediaLoadingSpinner`, `MaterialColor`), and deduplicated unit tests in `commonTest`.
  - Uses `compileOnly(libs.org.json)` in `commonMain` and `api(libs.org.json)` in `desktopMain` so Android uses the platform `org.json` without duplicate class conflicts.
  - Because `:shared` is a separate Gradle module from `:desktopApp` and `:androidApp`, symbols accessed by app modules (e.g., `readBoundedBytesOrThrow`, `GroupAnnouncementClient.computeBknFromCookies`, `ColorMath`) must be `public`, and nullable public `val` properties from `:shared` cannot be smart-cast directly across module boundaries in callers (bind to a local `val` first).
- **`:androidApp`**:
  - Uses **Coil 3 (`3.6.3`)** (`coil3.*`, `OkHttpNetworkFetcherFactory`, `AnimatedImageDecoder`) — do not reintroduce Coil 2 (`io.coil-kt:*` / `import coil.*`).
  - Keep `DiskCache` directory explicitly set to `File(cacheDir, "image_cache")` in `HikariaApplication.kt` so `MediaCacheManager` accounting and cleanup remain consistent.
- **`:desktopApp`**:
  - Keeps `project.file(...)` / `project.layout.projectDirectory` relative to `desktopApp/` (`native/macos`, `packaging/app-resources`, `packaging/macos`, `packaging/windows`, `packaging/arch`, `src/main/resources/icons`).
  - Packaging scripts in `desktopApp/packaging/**` invoke root `./gradlew :desktopApp:... -Phikaria.desktopOnly=true`.
- **Naming & Comment Hygiene**:
  - Never include `telegram` (case-insensitive) or other third-party reference client names in source code — including filenames, class/object/function/constant/variable names, comments, KDoc, or test strings. Always use neutral, feature-descriptive naming (e.g., `MessageSendTransition`, `PHOTO_EDITOR_PALETTE`).
- **Deferred to Phase 5 (currently platform-specific)**:
  - `ui/components/Avatar.kt` (Android uses Coil 3 `AsyncImage` + `HikariaTheme`; Desktop uses `DesktopMediaLoader`'s `CachedMediaImage` + `DesktopTheme`).
  - Static QQ face `.webp` assets (`androidApp/src/main/assets/faces/` vs `desktopApp/src/main/resources/qq_faces/`).
  - Heavy platform-coupled data classes (`AppStore.kt`, `LocalCacheStore.kt`, `MediaCacheManager.kt`, `LocalStickerLibrary.kt`, `ChatWallpaper.kt`, `SharePayload.kt`).

## Common Verification Commands

```bash
# Full monorepo verification (shared + desktop + android debug & release)
JAVA_HOME=/usr/lib/jvm/zulu-25 ./gradlew \
  :shared:desktopTest :shared:testAndroidHostTest \
  :desktopApp:test :desktopApp:createDistributable \
  :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:assembleRelease \
  --console=plain

# Desktop-only mode (simulates macOS/Windows CI without Android SDK)
JAVA_HOME=/usr/lib/jvm/zulu-25 ./gradlew :shared:desktopTest :desktopApp:test -Phikaria.desktopOnly=true --console=plain
```
