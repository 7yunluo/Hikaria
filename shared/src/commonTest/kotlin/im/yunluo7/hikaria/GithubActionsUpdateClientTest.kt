// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.CurrentAppBuild
import im.yunluo7.hikaria.data.DirectDownloadAsset
import im.yunluo7.hikaria.data.GithubActionsArtifact
import im.yunluo7.hikaria.data.GithubActionsRunInfo
import im.yunluo7.hikaria.data.GithubActionsUpdateClient
import im.yunluo7.hikaria.data.GithubActionsUpdateController
import im.yunluo7.hikaria.data.UpdateCheckStatus
import im.yunluo7.hikaria.data.UpdateDownloadProgress
import im.yunluo7.hikaria.data.UpdateDownloadState
import im.yunluo7.hikaria.data.UpdatePlatform
import im.yunluo7.hikaria.data.directAssetFormatLabel
import im.yunluo7.hikaria.data.normalizeCpuArch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.time.ZoneOffset

class GithubActionsUpdateClientTest {

    @Test
    fun parseIsoEpochSecondsHandlesUtcAndOffsetTimestamps() {
        val utc = GithubActionsUpdateClient.parseIsoEpochSeconds("2026-12-22T21:20:54Z")
        val plus8 = GithubActionsUpdateClient.parseIsoEpochSeconds("2026-12-23T05:20:54+08:00")
        assertTrue(utc > 0L)
        assertEquals(utc, plus8)
        assertEquals(0L, GithubActionsUpdateClient.parseIsoEpochSeconds(""))
        assertEquals(0L, GithubActionsUpdateClient.parseIsoEpochSeconds("not-a-timestamp"))
    }

    @Test
    fun extractWorkflowFileNameParsesGithubWorkflowRef() {
        assertEquals(
            "build-android.yml",
            GithubActionsUpdateClient.extractWorkflowFileName(
                "7yunluo/Hikaria/.github/workflows/build-android.yml@refs/heads/main",
            ),
        )
        assertEquals(
            "release.yml",
            GithubActionsUpdateClient.extractWorkflowFileName(
                "7yunluo/Hikaria/.github/workflows/release.yml@refs/tags/v0.3.0",
            ),
        )
        assertEquals("", GithubActionsUpdateClient.extractWorkflowFileName(""))
        assertEquals("", GithubActionsUpdateClient.extractWorkflowFileName("7yunluo/Hikaria/README.md"))
    }

    @Test
    fun parseSuccessfulRunsFiltersOutPullRequestsFailuresAndForks() {
        val json = """
            {
              "workflow_runs": [
                {
                  "id": 1001,
                  "run_number": 112,
                  "name": "Build Android APK",
                  "event": "pull_request",
                  "status": "completed",
                  "conclusion": "success",
                  "head_branch": "main",
                  "head_sha": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                  "created_at": "2026-12-22T22:00:00Z",
                  "updated_at": "2026-12-22T22:10:00Z",
                  "html_url": "https://github.com/7yunluo/Hikaria/actions/runs/1001",
                  "display_title": "PR run should be ignored",
                  "head_repository": { "full_name": "7yunluo/Hikaria" }
                },
                {
                  "id": 1002,
                  "run_number": 111,
                  "name": "Build Android APK",
                  "event": "push",
                  "status": "completed",
                  "conclusion": "failure",
                  "head_branch": "main",
                  "head_sha": "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                  "created_at": "2026-12-22T21:50:00Z",
                  "updated_at": "2026-12-22T21:55:00Z",
                  "html_url": "https://github.com/7yunluo/Hikaria/actions/runs/1002",
                  "head_repository": { "full_name": "7yunluo/Hikaria" }
                },
                {
                  "id": 1003,
                  "run_number": 110,
                  "name": "Build Android APK",
                  "event": "push",
                  "status": "completed",
                  "conclusion": "success",
                  "head_branch": "main",
                  "head_sha": "18f9f4a68b4c6b56d0008c55243cbe7830c78299",
                  "created_at": "2026-12-22T21:20:58Z",
                  "updated_at": "2026-12-22T21:30:28Z",
                  "html_url": "https://evil.example.com/phish",
                  "display_title": "fallback title",
                  "head_repository": { "full_name": "7yunluo/Hikaria" },
                  "head_commit": {
                    "message": "fix(installer): 修复安装程序问题\n\n详细说明",
                    "timestamp": "2026-12-22T21:20:54Z",
                    "author": { "name": "7Yunluo" }
                  }
                },
                {
                  "id": 1004,
                  "run_number": 109,
                  "name": "Build Android APK",
                  "event": "push",
                  "status": "completed",
                  "conclusion": "success",
                  "head_branch": "main",
                  "head_sha": "25c087a111111111111111111111111111111111",
                  "created_at": "2026-12-22T20:25:11Z",
                  "updated_at": "2026-12-22T20:35:00Z",
                  "html_url": "https://github.com/7yunluo/Hikaria/actions/runs/1004",
                  "head_repository": { "full_name": "someoneelse/Hikaria" }
                }
              ]
            }
        """.trimIndent()

        val runs = GithubActionsUpdateClient.parseSuccessfulRuns(json, workflowFile = "build-android.yml")
        assertEquals(1, runs.size)
        val run = runs.first()
        assertEquals(1003L, run.runId)
        assertEquals(110, run.runNumber)
        assertEquals("18f9f4a", run.shortSha)
        assertEquals("fix(installer): 修复安装程序问题", run.commitTitle)
        assertEquals("7Yunluo", run.commitAuthor)
        // Non-GitHub html_url must be sanitized back to official workflow URL
        assertEquals(GithubActionsUpdateClient.workflowPageUrl(UpdatePlatform.ANDROID), run.htmlUrl)
    }

    @Test
    fun evaluateUpdateStatusHandlesCiLocalReleaseAndAheadBuilds() {
        val latest = sampleRun(
            runId = 51172936732L,
            runNumber = 110,
            workflowFile = "build-android.yml",
            headSha = "18f9f4a68b4c6b56d0008c55243cbe7830c78299",
            commitEpochSeconds = 1_797_974_454L,
        )
        val older = sampleRun(
            runId = 51161259346L,
            runNumber = 109,
            workflowFile = "build-android.yml",
            headSha = "25c087a000000000000000000000000000000000",
            commitEpochSeconds = 1_797_970_000L,
        )

        // Same CI runId -> UP_TO_DATE
        assertEquals(
            UpdateCheckStatus.UP_TO_DATE,
            GithubActionsUpdateClient.evaluateUpdateStatus(
                CurrentAppBuild(
                    versionName = "0.3.0",
                    platform = UpdatePlatform.ANDROID,
                    commitSha = latest.headSha,
                    commitEpochSeconds = latest.commitEpochSeconds,
                    githubRunId = latest.runId,
                    githubRunNumber = latest.runNumber,
                    githubWorkflowFile = "build-android.yml",
                ),
                latest,
            ),
        )

        // Older CI run on same workflow -> UPDATE_AVAILABLE
        assertEquals(
            UpdateCheckStatus.UPDATE_AVAILABLE,
            GithubActionsUpdateClient.evaluateUpdateStatus(
                CurrentAppBuild(
                    versionName = "0.3.0",
                    platform = UpdatePlatform.ANDROID,
                    commitSha = older.headSha,
                    commitEpochSeconds = older.commitEpochSeconds,
                    githubRunId = older.runId,
                    githubRunNumber = older.runNumber,
                    githubWorkflowFile = "build-android.yml",
                ),
                latest,
            ),
        )

        // Same commit built via release.yml (different workflow, lower runNumber) -> UP_TO_DATE
        assertEquals(
            UpdateCheckStatus.UP_TO_DATE,
            GithubActionsUpdateClient.evaluateUpdateStatus(
                CurrentAppBuild(
                    versionName = "0.3.0",
                    platform = UpdatePlatform.ANDROID,
                    commitSha = latest.headSha,
                    commitEpochSeconds = latest.commitEpochSeconds,
                    githubRunId = 999999L,
                    githubRunNumber = 3,
                    githubWorkflowFile = "release.yml",
                ),
                latest,
            ),
        )

        // Same commit re-run on same workflow with higher runNumber -> UPDATE_AVAILABLE
        assertEquals(
            UpdateCheckStatus.UPDATE_AVAILABLE,
            GithubActionsUpdateClient.evaluateUpdateStatus(
                CurrentAppBuild(
                    versionName = "0.3.0",
                    platform = UpdatePlatform.ANDROID,
                    commitSha = latest.headSha,
                    commitEpochSeconds = latest.commitEpochSeconds,
                    githubRunId = 51170000000L,
                    githubRunNumber = 109,
                    githubWorkflowFile = "build-android.yml",
                ),
                latest,
            ),
        )

        // Local build ahead of latest Actions run (e.g. macOS lagging build or local commit) -> CURRENT_IS_NEWER
        assertEquals(
            UpdateCheckStatus.CURRENT_IS_NEWER,
            GithubActionsUpdateClient.evaluateUpdateStatus(
                CurrentAppBuild(
                    versionName = "0.3.0",
                    platform = UpdatePlatform.MACOS,
                    commitSha = "ffffffffffffffffffffffffffffffffffffffff",
                    commitEpochSeconds = latest.commitEpochSeconds + 3600L,
                ),
                latest.copy(workflowFile = "build-macos.yml"),
            ),
        )

        // Local build older than latest Actions run -> UPDATE_AVAILABLE
        assertEquals(
            UpdateCheckStatus.UPDATE_AVAILABLE,
            GithubActionsUpdateClient.evaluateUpdateStatus(
                CurrentAppBuild(
                    versionName = "0.3.0",
                    platform = UpdatePlatform.WINDOWS,
                    commitSha = older.headSha,
                    commitEpochSeconds = older.commitEpochSeconds,
                ),
                latest.copy(workflowFile = "build-windows.yml"),
                recentRuns = listOf(latest.copy(workflowFile = "build-windows.yml"), older.copy(workflowFile = "build-windows.yml")),
            ),
        )

        // Source build without git metadata -> UNKNOWN_CURRENT_BUILD
        assertEquals(
            UpdateCheckStatus.UNKNOWN_CURRENT_BUILD,
            GithubActionsUpdateClient.evaluateUpdateStatus(
                CurrentAppBuild(
                    versionName = "0.3.0",
                    platform = UpdatePlatform.ANDROID,
                ),
                latest,
            ),
        )
    }

    @Test
    fun selectRecommendedArtifactsMatchesPlatformArchAndDistro() {
        val windowsArtifacts = listOf(
            GithubActionsArtifact(1L, "Hikaria-Windows-x86_64", 153_000_000L, expired = false),
            GithubActionsArtifact(2L, "Hikaria-Windows-arm64", 143_000_000L, expired = false),
        )
        val winX64 = GithubActionsUpdateClient.selectRecommendedArtifacts(
            windowsArtifacts,
            CurrentAppBuild("0.3.0", UpdatePlatform.WINDOWS, arch = "amd64"),
        )
        assertEquals(listOf("Hikaria-Windows-x86_64"), winX64.map { it.name })

        val winArm = GithubActionsUpdateClient.selectRecommendedArtifacts(
            windowsArtifacts,
            CurrentAppBuild("0.3.0", UpdatePlatform.WINDOWS, arch = "aarch64"),
        )
        assertEquals(listOf("Hikaria-Windows-arm64"), winArm.map { it.name })

        val androidArtifacts = listOf(
            GithubActionsArtifact(3L, "Debug-Android-APKs", 93_000_000L, expired = false),
            GithubActionsArtifact(4L, "Hikaria-Android-Release", 67_000_000L, expired = false),
        )
        val releaseSelection = GithubActionsUpdateClient.selectRecommendedArtifacts(
            androidArtifacts,
            CurrentAppBuild("0.3.0", UpdatePlatform.ANDROID, isDebugBuild = false),
        )
        assertEquals(listOf("Hikaria-Android-Release"), releaseSelection.map { it.name })

        val debugSelection = GithubActionsUpdateClient.selectRecommendedArtifacts(
            androidArtifacts,
            CurrentAppBuild("0.3.0", UpdatePlatform.ANDROID, isDebugBuild = true),
        )
        assertEquals(listOf("Debug-Android-APKs", "Hikaria-Android-Release"), debugSelection.map { it.name })

        val linuxArtifacts = listOf(
            GithubActionsArtifact(5L, "Hikaria-Ubuntu-x86_64", 307_000_000L, expired = false),
            GithubActionsArtifact(6L, "Hikaria-ArchLinux-x86_64", 156_000_000L, expired = false),
            GithubActionsArtifact(7L, "Hikaria-Ubuntu-arm64", 302_000_000L, expired = false),
        )
        val archLinux = GithubActionsUpdateClient.selectRecommendedArtifacts(
            linuxArtifacts,
            CurrentAppBuild("0.3.0", UpdatePlatform.LINUX, arch = "x86_64", linuxDistroHint = "arch"),
        )
        assertEquals(listOf("Hikaria-ArchLinux-x86_64", "Hikaria-Ubuntu-x86_64"), archLinux.map { it.name })

        val expiredOnly = listOf(
            GithubActionsArtifact(8L, "Hikaria-macOS-arm64", 150_000_000L, expired = true),
        )
        assertTrue(
            GithubActionsUpdateClient.selectRecommendedArtifacts(
                expiredOnly,
                CurrentAppBuild("0.3.0", UpdatePlatform.MACOS, arch = "arm64"),
            ).isEmpty(),
        )
    }

    @Test
    fun formatHttpErrorDistinguishesRateLimitFromGenericFailure() {
        val rateLimited = GithubActionsUpdateClient.formatHttpError(
            code = 403,
            rateRemaining = "0",
            rateResetEpochSeconds = 1_797_980_400L,
            zoneId = ZoneOffset.UTC,
        )
        assertTrue(rateLimited.contains("请求频率已达上限"))
        assertTrue(rateLimited.contains("23:00"))

        val serverError = GithubActionsUpdateClient.formatHttpError(code = 502)
        assertEquals("GitHub API 返回 HTTP 502", serverError)
    }

    @Test
    fun checkForUpdatesEndToEndWithMockTransport() = runBlocking {
        val requestedPaths = mutableListOf<String>()
        val mockClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val url = chain.request().url
                    requestedPaths += url.encodedPath
                    val (code, body, headers) = when {
                        url.encodedPath.endsWith("/actions/workflows/build-windows.yml/runs") -> Triple(
                            200,
                            """
                            {
                              "workflow_runs": [
                                {
                                  "id": 51172936208,
                                  "run_number": 106,
                                  "name": "Build Windows Installer",
                                  "event": "push",
                                  "status": "completed",
                                  "conclusion": "success",
                                  "head_branch": "main",
                                  "head_sha": "18f9f4a68b4c6b56d0008c55243cbe7830c78299",
                                  "created_at": "2026-12-22T21:20:58Z",
                                  "updated_at": "2026-12-22T21:28:37Z",
                                  "html_url": "https://github.com/7yunluo/Hikaria/actions/runs/51172936208",
                                  "display_title": "fix(installer): 修复 Windows 安装程序",
                                  "head_repository": { "full_name": "7yunluo/Hikaria" },
                                  "head_commit": {
                                    "message": "fix(installer): 修复 Windows 安装程序",
                                    "timestamp": "2026-12-22T21:20:54Z",
                                    "author": { "name": "7Yunluo" }
                                  }
                                }
                              ]
                            }
                            """.trimIndent(),
                            emptyMap<String, String>(),
                        )
                        url.encodedPath.endsWith("/actions/runs/51172936208/artifacts") -> Triple(
                            200,
                            """
                            {
                              "artifacts": [
                                { "id": 1, "name": "Hikaria-Windows-x86_64", "size_in_bytes": 153384327, "expired": false },
                                { "id": 2, "name": "Hikaria-Windows-arm64", "size_in_bytes": 143092699, "expired": false }
                              ]
                            }
                            """.trimIndent(),
                            emptyMap(),
                        )
                        url.encodedPath.endsWith("/commits") -> Triple(
                            200,
                            """
                            [
                              {
                                "sha": "18f9f4a68b4c6b56d0008c55243cbe7830c78299",
                                "commit": {
                                  "message": "fix(installer): 修复 Windows 安装程序",
                                  "author": { "name": "7Yunluo", "date": "2026-12-22T21:20:54Z" }
                                }
                              },
                              {
                                "sha": "25c087a000000000000000000000000000000000",
                                "commit": {
                                  "message": "fix(desktop): 修复系统字体列表截断",
                                  "author": { "name": "7Yunluo", "date": "2026-12-22T20:25:11Z" }
                                }
                              },
                              {
                                "sha": "fdc4d63000000000000000000000000000000000",
                                "commit": {
                                  "message": "fix(test): 修复测试",
                                  "author": { "name": "7Yunluo", "date": "2026-12-22T19:00:00Z" }
                                }
                              }
                            ]
                            """.trimIndent(),
                            emptyMap(),
                        )
                        else -> Triple(404, """{"message":"Not Found"}""", emptyMap())
                    }
                    val builder = Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("OK")
                        .body(body.toResponseBody("application/json".toMediaType()))
                    headers.forEach { (k, v) -> builder.addHeader(k, v) }
                    builder.build()
                },
            )
            .build()

        val updater = GithubActionsUpdateClient(client = mockClient)

        // 1) Older build -> UPDATE_AVAILABLE with aheadBy=2, commits, and matched x86_64 artifact
        val updateResult = updater.checkForUpdates(
            CurrentAppBuild(
                versionName = "0.3.0",
                platform = UpdatePlatform.WINDOWS,
                arch = "x86_64",
                commitSha = "fdc4d63000000000000000000000000000000000",
                commitEpochSeconds = 1_797_966_000L,
                githubRunId = 51100000000L,
                githubRunNumber = 104,
                githubWorkflowFile = "build-windows.yml",
            ),
        )
        assertEquals(UpdateCheckStatus.UPDATE_AVAILABLE, updateResult.status)
        val latest = updateResult.latestRun
        assertNotNull(latest)
        assertEquals(106, latest!!.runNumber)
        assertEquals(2, latest.aheadBy)
        assertEquals(2, latest.recentCommits.size)
        assertEquals(listOf("Hikaria-Windows-x86_64"), latest.recommendedArtifacts.map { it.name })
        assertTrue(requestedPaths.any { it.endsWith("/commits") })

        // 2) Up-to-date build -> UP_TO_DATE and does NOT call /commits
        requestedPaths.clear()
        val upToDateResult = updater.checkForUpdates(
            CurrentAppBuild(
                versionName = "0.3.0",
                platform = UpdatePlatform.WINDOWS,
                arch = "x86_64",
                commitSha = "18f9f4a68b4c6b56d0008c55243cbe7830c78299",
                commitEpochSeconds = 1_797_974_454L,
                githubRunId = 51172936208L,
                githubRunNumber = 106,
                githubWorkflowFile = "build-windows.yml",
            ),
        )
        assertEquals(UpdateCheckStatus.UP_TO_DATE, upToDateResult.status)
        assertFalse(requestedPaths.any { it.endsWith("/commits") })
        assertNull(upToDateResult.latestRun?.aheadBy)
    }

    @Test
    fun platformAndArchHelpersAndBuildTagLabelWork() {
        assertEquals(UpdatePlatform.WINDOWS, UpdatePlatform.detectDesktop("Windows 11"))
        assertEquals(UpdatePlatform.MACOS, UpdatePlatform.detectDesktop("Mac OS X"))
        assertEquals(UpdatePlatform.LINUX, UpdatePlatform.detectDesktop("Linux"))
        assertEquals("x86_64", normalizeCpuArch("amd64"))
        assertEquals("arm64", normalizeCpuArch("aarch64"))

        val ciBuild = CurrentAppBuild(
            versionName = "0.3.0",
            platform = UpdatePlatform.ANDROID,
            commitSha = "18f9f4a68b4c",
            githubRunNumber = 110,
        )
        assertEquals("v0.3.0 · #110 (18f9f4a)", ciBuild.buildTagLabel)

        val localBuild = CurrentAppBuild(
            versionName = "0.3.0",
            platform = UpdatePlatform.WINDOWS,
            commitSha = "18f9f4a68b4c",
        )
        assertEquals("v0.3.0 (18f9f4a)", localBuild.buildTagLabel)
    }

    @Test
    fun parseNightlyManifestValidatesUrlsShaAndSelectsLinuxDistro() {
        val validSha = "a".repeat(64)
        val raw = "\uFEFF" + """
            {
              "schemaVersion": 1,
              "platform": "linux",
              "arch": "x86_64",
              "versionName": "0.3.0",
              "commitSha": "212baba017460541153555190d8b05455e7d252d",
              "commitEpochSeconds": 1797976097,
              "commitTitle": "feat(about): 新增更新检查",
              "commitAuthor": "7Yunluo",
              "runId": 51190000001,
              "runNumber": 89,
              "workflowFile": "build-linux.yml",
              "workflowName": "Build Linux Packages",
              "branch": "main",
              "updatedEpochSeconds": 1797976500,
              "htmlUrl": "https://github.com/7yunluo/Hikaria/actions/runs/51190000001",
              "assets": [
                {
                  "name": "Hikaria-nightly-ubuntu-amd64.deb",
                  "sizeBytes": 120000000,
                  "sha256": "$validSha",
                  "downloadUrl": "https://github.com/7yunluo/Hikaria/releases/download/nightly/Hikaria-nightly-ubuntu-amd64.deb"
                },
                {
                  "name": "hikaria-desktop-nightly-x86_64.pkg.tar.zst",
                  "sizeBytes": 115000000,
                  "sha256": "$validSha",
                  "downloadUrl": "https://github.com/7yunluo/Hikaria/releases/download/nightly/hikaria-desktop-nightly-x86_64.pkg.tar.zst"
                },
                {
                  "name": "Hikaria-nightly-linux-x86_64.tar.gz",
                  "sizeBytes": 110000000,
                  "sha256": "$validSha",
                  "downloadUrl": "https://github.com/7yunluo/Hikaria/releases/download/nightly/Hikaria-nightly-linux-x86_64.tar.gz"
                },
                {
                  "name": "../evil.bin",
                  "sizeBytes": 123,
                  "sha256": "$validSha",
                  "downloadUrl": "https://github.com/7yunluo/Hikaria/releases/download/nightly/evil.bin"
                },
                {
                  "name": "phish.exe",
                  "sizeBytes": 123,
                  "sha256": "$validSha",
                  "downloadUrl": "https://evil.example.com/phish.exe"
                }
              ]
            }
        """.trimIndent()

        val parsed = GithubActionsUpdateClient.parseNightlyManifest(raw, "build-linux.yml")
        assertNotNull(parsed)
        assertEquals(3, parsed!!.directAssets.size)
        assertEquals("212baba", parsed.shortSha)

        val archOrdered = GithubActionsUpdateClient.selectRecommendedDirectAssets(
            parsed.directAssets,
            CurrentAppBuild("0.3.0", UpdatePlatform.LINUX, arch = "x86_64", linuxDistroHint = "arch"),
        )
        assertEquals("hikaria-desktop-nightly-x86_64.pkg.tar.zst", archOrdered.first().name)

        val ubuntuOrdered = GithubActionsUpdateClient.selectRecommendedDirectAssets(
            parsed.directAssets,
            CurrentAppBuild("0.3.0", UpdatePlatform.LINUX, arch = "x86_64", linuxDistroHint = "ubuntu"),
        )
        assertEquals("Hikaria-nightly-ubuntu-amd64.deb", ubuntuOrdered.first().name)

        assertEquals(
            "Hikaria-212baba-android-universal.apk",
            GithubActionsUpdateClient.buildLocalUpdateFileName("212baba", "Hikaria-nightly-android-universal.apk"),
        )
        assertEquals("Arch Linux (.pkg.tar.zst)", directAssetFormatLabel("hikaria-desktop-nightly-x86_64.pkg.tar.zst"))
    }

    @Test
    fun checkForUpdatesPrefersNightlyManifestAndDownloadsWithSha256Verification() = runBlocking {
        val payloadBytes = "hikaria-update-binary-payload-v0.3.0-test".toByteArray(Charsets.UTF_8)
        val payloadSha = MessageDigest.getInstance("SHA-256")
            .digest(payloadBytes)
            .joinToString("") { "%02x".format(it) }

        val requestedUrls = mutableListOf<String>()
        val mockClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val url = chain.request().url.toString()
                    requestedUrls += url
                    when {
                        url.endsWith("/releases/download/nightly/build-meta-android.json") -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(
                                """
                                {
                                  "schemaVersion": 1,
                                  "platform": "android",
                                  "arch": "universal",
                                  "versionName": "0.3.0",
                                  "commitSha": "212baba017460541153555190d8b05455e7d252d",
                                  "commitEpochSeconds": 1797976097,
                                  "commitTitle": "feat(about): 支持直链更新",
                                  "commitAuthor": "7Yunluo",
                                  "runId": 51199999999,
                                  "runNumber": 111,
                                  "workflowFile": "build-android.yml",
                                  "workflowName": "Build Android APK",
                                  "branch": "main",
                                  "updatedEpochSeconds": 1797976200,
                                  "htmlUrl": "https://github.com/7yunluo/Hikaria/actions/runs/51199999999",
                                  "assets": [
                                    {
                                      "name": "Hikaria-nightly-android-universal.apk",
                                      "sizeBytes": ${payloadBytes.size},
                                      "sha256": "$payloadSha",
                                      "downloadUrl": "https://github.com/7yunluo/Hikaria/releases/download/nightly/Hikaria-nightly-android-universal.apk"
                                    }
                                  ]
                                }
                                """.trimIndent().toResponseBody("application/json".toMediaType()),
                            )
                            .build()
                        url.endsWith("/releases/download/nightly/Hikaria-nightly-android-universal.apk") -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .header("Content-Length", payloadBytes.size.toString())
                            .body(payloadBytes.toResponseBody("application/octet-stream".toMediaType()))
                            .build()
                        else -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body("{}".toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                },
            )
            .build()

        val updater = GithubActionsUpdateClient(client = mockClient)

        // Up-to-date check hits ONLY nightly manifest (zero api.github.com calls!)
        val upToDate = updater.checkForUpdates(
            CurrentAppBuild(
                versionName = "0.3.0",
                platform = UpdatePlatform.ANDROID,
                commitSha = "212baba017460541153555190d8b05455e7d252d",
                commitEpochSeconds = 1797976097L,
                githubRunId = 51199999999L,
                githubRunNumber = 111,
                githubWorkflowFile = "build-android.yml",
            ),
        )
        assertEquals(UpdateCheckStatus.UP_TO_DATE, upToDate.status)
        assertTrue(upToDate.latestRun?.hasDirectDownload == true)
        assertFalse(requestedUrls.any { it.contains("api.github.com") })

        // Download asset verifies SHA-256 and writes clean file
        val tempDir = Files.createTempDirectory("hikaria-update-test").toFile()
        try {
            val staleFile = File(tempDir, "old-update.apk").apply { writeText("stale") }
            val asset = upToDate.latestRun!!.primaryDirectAsset!!
            val progresses = mutableListOf<UpdateDownloadProgress>()
            var verifyingCalled = false
            val dlState = updater.downloadAsset(
                asset = asset,
                shortSha = "212baba",
                destDir = tempDir,
                versionName = "0.3.0",
                onProgress = { progresses += it },
                onVerifying = { verifyingCalled = true },
            )
            assertTrue(dlState is UpdateDownloadState.Downloaded)
            val downloaded = dlState as UpdateDownloadState.Downloaded
            assertEquals(payloadSha, downloaded.sha256)
            assertTrue(File(downloaded.localPath).isFile)
            assertFalse(staleFile.exists())
            assertTrue(verifyingCalled)
            assertTrue(progresses.isNotEmpty())

            // Second call reuses verified cached file without hitting network
            requestedUrls.clear()
            val cachedState = updater.downloadAsset(
                asset = asset,
                shortSha = "212baba",
                destDir = tempDir,
            )
            assertTrue(cachedState is UpdateDownloadState.Downloaded)
            assertTrue(requestedUrls.isEmpty())

            // Mismatched SHA-256 must fail cleanly
            val badShaState = updater.downloadAsset(
                asset = asset.copy(sha256 = "0".repeat(64)),
                shortSha = "badsha1",
                destDir = tempDir,
            )
            assertTrue(badShaState is UpdateDownloadState.Failed)
            assertTrue((badShaState as UpdateDownloadState.Failed).message.contains("SHA-256"))

            // Untrusted URL must be rejected before HTTP
            requestedUrls.clear()
            val untrusted = updater.downloadAsset(
                asset = DirectDownloadAsset(
                    name = "evil.exe",
                    sizeInBytes = 10L,
                    sha256 = payloadSha,
                    downloadUrl = "https://evil.example.com/evil.exe",
                ),
                shortSha = "212baba",
                destDir = tempDir,
            )
            assertTrue(untrusted is UpdateDownloadState.Failed)
            assertTrue(requestedUrls.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun sampleRun(
        runId: Long,
        runNumber: Int,
        workflowFile: String,
        headSha: String,
        commitEpochSeconds: Long,
    ): GithubActionsRunInfo = GithubActionsRunInfo(
        runId = runId,
        runNumber = runNumber,
        workflowFile = workflowFile,
        workflowName = workflowFile,
        branch = "main",
        event = "push",
        headSha = headSha,
        commitTitle = "sample commit",
        commitAuthor = "7Yunluo",
        commitEpochSeconds = commitEpochSeconds,
        updatedEpochSeconds = commitEpochSeconds + 300L,
        htmlUrl = "https://github.com/7yunluo/Hikaria/actions/runs/$runId",
    )

    @Test
    fun updateControllerAutoCheckThrottlesPreservesStateOnErrorAndMatchesUpdateAvailability() = runBlocking {
        var nowMs = 1_000_000L
        var requestCount = 0
        var mode = "update"
        val validSha = "a".repeat(64)

        val mockClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val url = chain.request().url.toString()
                    if (url.endsWith("/releases/download/nightly/build-meta-android.json")) {
                        requestCount += 1
                    }
                    when {
                        mode == "error" -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(503)
                            .message("Service Unavailable")
                            .body("""{"message":"error"}""".toResponseBody("application/json".toMediaType()))
                            .build()
                        url.endsWith("/releases/download/nightly/build-meta-android.json") -> {
                            val (sha, runId, runNumber, commitEpoch) = when (mode) {
                                "update" -> listOf("2222222222222222222222222222222222222222", 200L, 12, 1_800_000_200L)
                                "older" -> listOf("0000000000000000000000000000000000000000", 100L, 8, 1_799_999_000L)
                                else -> listOf("1111111111111111111111111111111111111111", 150L, 10, 1_800_000_000L)
                            }
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(
                                    """
                                    {
                                      "schemaVersion": 1,
                                      "platform": "android",
                                      "arch": "universal",
                                      "versionName": "1.0.0",
                                      "commitSha": "$sha",
                                      "commitEpochSeconds": $commitEpoch,
                                      "commitTitle": "build $mode",
                                      "commitAuthor": "7Yunluo",
                                      "runId": $runId,
                                      "runNumber": $runNumber,
                                      "workflowFile": "build-android.yml",
                                      "workflowName": "Build Android APK",
                                      "branch": "main",
                                      "updatedEpochSeconds": $commitEpoch,
                                      "htmlUrl": "https://github.com/7yunluo/Hikaria/actions/runs/$runId",
                                      "assets": [
                                        {
                                          "name": "Hikaria-nightly-android-universal.apk",
                                          "sizeBytes": 100,
                                          "sha256": "$validSha",
                                          "downloadUrl": "https://github.com/7yunluo/Hikaria/releases/download/nightly/Hikaria-nightly-android-universal.apk"
                                        }
                                      ]
                                    }
                                    """.trimIndent().toResponseBody("application/json".toMediaType()),
                                )
                                .build()
                        }
                        else -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body("{}".toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                },
            )
            .build()

        val currentBuild = CurrentAppBuild(
            versionName = "1.0.0",
            platform = UpdatePlatform.ANDROID,
            commitSha = "1111111111111111111111111111111111111111",
            commitEpochSeconds = 1_800_000_000L,
            githubRunId = 150L,
            githubRunNumber = 10,
            githubWorkflowFile = "build-android.yml",
        )
        val unknownBuild = CurrentAppBuild(
            versionName = "1.0.0",
            platform = UpdatePlatform.ANDROID,
        )

        // 1) Initial error leaves lastResult null, throttles retry for 15 minutes, then succeeds
        mode = "error"
        val errorFirstController = GithubActionsUpdateController(
            client = GithubActionsUpdateClient(client = mockClient),
            clock = { nowMs },
        )
        assertFalse(errorFirstController.hasAvailableUpdate)
        val firstFail = errorFirstController.checkIfDue(currentBuild)
        assertEquals(UpdateCheckStatus.ERROR, firstFail?.status)
        assertNull(errorFirstController.lastResult)
        assertFalse(errorFirstController.hasAvailableUpdate)
        val countAfterFail = requestCount

        nowMs += GithubActionsUpdateController.DEFAULT_AUTO_CHECK_RETRY_INTERVAL_MS - 1L
        assertNull(errorFirstController.checkIfDue(currentBuild))
        assertEquals(countAfterFail, requestCount)

        nowMs += 1L
        mode = "update"
        val recovered = errorFirstController.checkIfDue(currentBuild)
        assertEquals(UpdateCheckStatus.UPDATE_AVAILABLE, recovered?.status)
        assertTrue(errorFirstController.hasAvailableUpdate)

        // 2) Throttles for 6 hours after success, preserves UPDATE_AVAILABLE on transient error, clears on UP_TO_DATE
        val countAfterUpdate = requestCount
        nowMs += GithubActionsUpdateController.DEFAULT_AUTO_CHECK_INTERVAL_MS - 1L
        assertNull(errorFirstController.checkIfDue(currentBuild))
        assertEquals(countAfterUpdate, requestCount)

        nowMs += 1L
        mode = "error"
        val transientError = errorFirstController.checkIfDue(currentBuild)
        assertEquals(UpdateCheckStatus.ERROR, transientError?.status)
        assertEquals(UpdateCheckStatus.UPDATE_AVAILABLE, errorFirstController.lastResult?.status)
        assertTrue(errorFirstController.hasAvailableUpdate)

        val countAfterTransient = requestCount
        nowMs += GithubActionsUpdateController.DEFAULT_AUTO_CHECK_RETRY_INTERVAL_MS - 1L
        assertNull(errorFirstController.checkIfDue(currentBuild))
        assertEquals(countAfterTransient, requestCount)

        nowMs += 1L
        mode = "same"
        val upToDate = errorFirstController.checkIfDue(currentBuild)
        assertEquals(UpdateCheckStatus.UP_TO_DATE, upToDate?.status)
        assertFalse(errorFirstController.hasAvailableUpdate)

        // 3) UNKNOWN_CURRENT_BUILD and CURRENT_IS_NEWER keep hasAvailableUpdate false
        mode = "update"
        val statusController = GithubActionsUpdateController(
            client = GithubActionsUpdateClient(client = mockClient),
            clock = { nowMs },
        )
        val unknownRes = statusController.check(unknownBuild)
        assertEquals(UpdateCheckStatus.UNKNOWN_CURRENT_BUILD, unknownRes.status)
        assertFalse(statusController.hasAvailableUpdate)
        // Manual check() reset the 6-hour interval
        assertNull(statusController.checkIfDue(unknownBuild))

        nowMs += GithubActionsUpdateController.DEFAULT_AUTO_CHECK_INTERVAL_MS
        mode = "older"
        val newerRes = statusController.checkIfDue(currentBuild)
        assertEquals(UpdateCheckStatus.CURRENT_IS_NEWER, newerRes?.status)
        assertFalse(statusController.hasAvailableUpdate)
    }
}
