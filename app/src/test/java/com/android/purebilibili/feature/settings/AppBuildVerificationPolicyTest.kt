package com.android.purebilibili.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppBuildVerificationPolicyTest {
    @Test
    fun anotherReleaseMustNotSupplyTheInstalledApkDigestOrProvenance() {
        val state = resolveAppBuildVerificationState(
            currentVersion = "0.16.1.focus.1",
            localBuildCommitSha = "local",
            localWorkflowRunId = "",
            localWorkflowRunUrl = "",
            localReleaseTag = "",
            localApkSha256 = "feedbeef",
            remoteRelease = AppUpdateCheckResult(
                isUpdateAvailable = false,
                currentVersion = "0.16.1.focus.1",
                latestVersion = "0.7.9-beta.7.focus.1",
                releaseUrl = "https://example.com/release",
                releaseNotes = "",
                publishedAt = null,
                assets = listOf(AppUpdateAsset(
                    name = "BiliPai-Focus-0.7.9-beta.7.focus.1.apk",
                    downloadUrl = "https://example.com/app.apk",
                    sizeBytes = 100,
                    contentType = "application/vnd.android.package-archive",
                    digest = "sha256:abcd1234",
                )),
                message = "",
                buildMetadata = AppReleaseBuildMetadata(gitCommitSha = "other", workflowRunId = "100"),
                verificationMetadata = AppReleaseVerificationMetadata(attestationUrl = "https://example.com/proof"),
            ),
        )
        assertEquals(AppBuildVerificationStatus.UNVERIFIED, state.status)
        assertEquals("feedbeef", state.localApkSha256)
        assertEquals(null, state.remoteApkSha256)
        assertEquals(null, state.sourceCommitSha)
        assertEquals(null, state.workflowRunId)
        assertEquals(null, state.releaseTag)
        assertEquals(false, state.hasAttestation)
    }


    @Test
    fun `resolveAppBuildVerificationState returns verified when immutable release digest matches local apk`() {
        val state = resolveAppBuildVerificationState(
            currentVersion = "7.3.3",
            localBuildCommitSha = "abcdef1234567890",
            localWorkflowRunId = "123456789",
            localWorkflowRunUrl = "https://github.com/AIALRA-0/BiliPai_Focus/actions/runs/123456789",
            localReleaseTag = "v7.3.3",
            localApkSha256 = "feedbeef",
            remoteRelease = AppUpdateCheckResult(
                isUpdateAvailable = false,
                currentVersion = "7.3.3",
                latestVersion = "7.3.3",
                releaseUrl = "https://example.com/release",
                releaseNotes = "notes",
                publishedAt = null,
                assets = listOf(
                    AppUpdateAsset(
                        name = "BiliPai-Focus-7.3.3.apk",
                        downloadUrl = "https://example.com/app.apk",
                        sizeBytes = 100,
                        contentType = "application/vnd.android.package-archive",
                        digest = "sha256:feedbeef"
                    )
                ),
                message = "已是最新版本",
                releaseIsImmutable = true,
                buildMetadata = AppReleaseBuildMetadata(
                    gitCommitSha = "abcdef1234567890",
                    workflowRunId = "123456789",
                    workflowRunUrl = "https://github.com/AIALRA-0/BiliPai_Focus/actions/runs/123456789",
                    releaseTag = "v7.3.3"
                ),
                verificationMetadata = AppReleaseVerificationMetadata(
                    attestationUrl = "https://github.com/AIALRA-0/BiliPai_Focus/attestations/123"
                )
            )
        )

        assertEquals(AppBuildVerificationStatus.VERIFIED, state.status)
        assertEquals("已验证", resolveAppBuildVerificationLabel(state.status))
        assertEquals(true, state.hasAttestation)
        assertTrue(state.summary.contains("SHA-256"))
        assertTrue(state.summary.contains("发布已锁定"))
    }

    @Test
    fun `resolveAppBuildVerificationState reports missing evidence when only embedded provenance exists`() {
        val state = resolveAppBuildVerificationState(
            currentVersion = "7.3.3",
            localBuildCommitSha = "abcdef1234567890",
            localWorkflowRunId = "123456789",
            localWorkflowRunUrl = "https://github.com/AIALRA-0/BiliPai_Focus/actions/runs/123456789",
            localReleaseTag = "v7.3.3",
            localApkSha256 = null,
            remoteRelease = null
        )

        assertEquals(AppBuildVerificationStatus.EVIDENCE_MISSING, state.status)
        assertEquals(null, state.remoteApkSha256)
    }

    @Test
    fun `resolveAppBuildVerificationState reports a mutable release when digest and build source match`() {
        val state = resolveAppBuildVerificationState(
            currentVersion = "7.3.3",
            localBuildCommitSha = "abcdef1234567890",
            localWorkflowRunId = "123456789",
            localWorkflowRunUrl = "https://github.com/AIALRA-0/BiliPai_Focus/actions/runs/123456789",
            localReleaseTag = "v7.3.3",
            localApkSha256 = "feedbeef",
            remoteRelease = AppUpdateCheckResult(
                isUpdateAvailable = false,
                currentVersion = "7.3.3",
                latestVersion = "7.3.3",
                releaseUrl = "https://example.com/release",
                releaseNotes = "notes",
                publishedAt = null,
                assets = listOf(
                    AppUpdateAsset(
                        name = "BiliPai-Focus-7.3.3.apk",
                        downloadUrl = "https://example.com/app.apk",
                        sizeBytes = 100,
                        contentType = "application/vnd.android.package-archive",
                        digest = "sha256:feedbeef"
                    )
                ),
                message = "已是最新版本",
                releaseIsImmutable = false,
                buildMetadata = AppReleaseBuildMetadata(
                    gitCommitSha = "abcdef1234567890",
                    workflowRunId = "123456789",
                    workflowRunUrl = "https://github.com/AIALRA-0/BiliPai_Focus/actions/runs/123456789",
                    releaseTag = "v7.3.3"
                )
            )
        )

        assertEquals(AppBuildVerificationStatus.RELEASE_MUTABLE, state.status)
        assertEquals("发布未锁定", resolveAppBuildVerificationLabel(state.status))
        assertTrue(state.summary.contains("发布内容仍可修改"))
        assertTrue(state.summary.contains("构建来源信息都与当前 GitHub Release 记录一致"))
    }

    @Test
    fun `resolveAppBuildVerificationState returns likely verified when immutable release digest matches without embedded provenance`() {
        val state = resolveAppBuildVerificationState(
            currentVersion = "7.4.0",
            localBuildCommitSha = "local",
            localWorkflowRunId = "",
            localWorkflowRunUrl = "",
            localReleaseTag = "",
            localApkSha256 = "feedbeef",
            remoteRelease = AppUpdateCheckResult(
                isUpdateAvailable = false,
                currentVersion = "7.4.0",
                latestVersion = "7.4.0",
                releaseUrl = "https://example.com/release",
                releaseNotes = "notes",
                publishedAt = null,
                assets = listOf(
                    AppUpdateAsset(
                        name = "BiliPai-Focus-7.4.0.apk",
                        downloadUrl = "https://example.com/app.apk",
                        sizeBytes = 100,
                        contentType = "application/vnd.android.package-archive",
                        digest = "sha256:feedbeef"
                    )
                ),
                message = "已是最新版本",
                releaseIsImmutable = true,
                buildMetadata = AppReleaseBuildMetadata(
                    gitCommitSha = "abcdef1234567890",
                    workflowRunId = "123456789",
                    workflowRunUrl = "https://github.com/AIALRA-0/BiliPai_Focus/actions/runs/123456789",
                    releaseTag = "v7.4.0"
                ),
                verificationMetadata = AppReleaseVerificationMetadata(
                    attestationUrl = "https://github.com/AIALRA-0/BiliPai_Focus/attestations/123"
                )
            )
        )

        assertEquals(AppBuildVerificationStatus.LIKELY_VERIFIED, state.status)
        assertEquals("abcdef1234567890", state.sourceCommitSha)
        assertEquals("123456789", state.workflowRunId)
        assertEquals("v7.4.0", state.releaseTag)
        assertTrue(state.summary.contains("SHA-256"))
    }

    @Test
    fun `resolveAppBuildVerificationState reports mutable release when digest matches without embedded provenance`() {
        val state = resolveAppBuildVerificationState(
            currentVersion = "7.4.0",
            localBuildCommitSha = "local",
            localWorkflowRunId = "",
            localWorkflowRunUrl = "",
            localReleaseTag = "",
            localApkSha256 = "feedbeef",
            remoteRelease = AppUpdateCheckResult(
                isUpdateAvailable = false,
                currentVersion = "7.4.0",
                latestVersion = "7.4.0",
                releaseUrl = "https://example.com/release",
                releaseNotes = "notes",
                publishedAt = null,
                assets = listOf(
                    AppUpdateAsset(
                        name = "BiliPai-Focus-7.4.0.apk",
                        downloadUrl = "https://example.com/app.apk",
                        sizeBytes = 100,
                        contentType = "application/vnd.android.package-archive",
                        digest = "sha256:feedbeef"
                    )
                ),
                message = "已是最新版本",
                releaseIsImmutable = false,
                buildMetadata = AppReleaseBuildMetadata(
                    releaseTag = "v7.4.0"
                )
            )
        )

        assertEquals(AppBuildVerificationStatus.RELEASE_MUTABLE, state.status)
        assertEquals("v7.4.0", state.releaseTag)
        assertTrue(state.summary.contains("SHA-256"))
        assertTrue(state.summary.contains("发布内容仍可修改"))
    }

    @Test
    fun `digest mismatch is reported before mutable release status`() {
        val state = resolveAppBuildVerificationState(
            currentVersion = "7.4.0",
            localBuildCommitSha = "abcdef1234567890",
            localWorkflowRunId = "123456789",
            localWorkflowRunUrl = "https://example.com/run/123456789",
            localReleaseTag = "v7.4.0",
            localApkSha256 = "feedbeef",
            remoteRelease = AppUpdateCheckResult(
                isUpdateAvailable = false,
                currentVersion = "7.4.0",
                latestVersion = "7.4.0",
                releaseUrl = "https://example.com/release",
                releaseNotes = "",
                publishedAt = null,
                assets = listOf(
                    AppUpdateAsset(
                        name = "BiliPai-Focus-7.4.0.apk",
                        downloadUrl = "https://example.com/app.apk",
                        sizeBytes = 100,
                        contentType = "application/vnd.android.package-archive",
                        digest = "sha256:deadbeef",
                    )
                ),
                message = "",
                releaseIsImmutable = false,
                buildMetadata = AppReleaseBuildMetadata(
                    gitCommitSha = "abcdef1234567890",
                    workflowRunId = "123456789",
                    releaseTag = "v7.4.0",
                ),
                releaseTag = "v7.4.0",
            ),
        )

        assertEquals(AppBuildVerificationStatus.DIGEST_MISMATCH, state.status)
        assertEquals("摘要不符", resolveAppBuildVerificationLabel(state.status))
        assertTrue(state.summary.contains("摘要不一致"))
    }

    @Test
    fun `conflicting GitHub asset and build metadata digests cannot verify an installed apk`() {
        val state = resolveAppBuildVerificationState(
            currentVersion = "7.4.0",
            localBuildCommitSha = "abcdef1234567890",
            localWorkflowRunId = "123456789",
            localWorkflowRunUrl = "https://example.com/run/123456789",
            localReleaseTag = "v7.4.0",
            localApkSha256 = "feedbeef",
            remoteRelease = AppUpdateCheckResult(
                isUpdateAvailable = false,
                currentVersion = "7.4.0",
                latestVersion = "7.4.0",
                releaseUrl = "https://example.com/release",
                releaseNotes = "",
                publishedAt = null,
                assets = listOf(
                    AppUpdateAsset(
                        name = "BiliPai-Focus-7.4.0.apk",
                        downloadUrl = "https://example.com/app.apk",
                        sizeBytes = 100,
                        contentType = "application/vnd.android.package-archive",
                        digest = "sha256:feedbeef",
                    )
                ),
                message = "",
                releaseIsImmutable = true,
                buildMetadata = AppReleaseBuildMetadata(
                    gitCommitSha = "abcdef1234567890",
                    workflowRunId = "123456789",
                    releaseTag = "v7.4.0",
                    artifacts = listOf(
                        AppReleaseBuildArtifact("BiliPai-Focus-7.4.0.apk", "deadbeef", 100)
                    ),
                ),
                releaseTag = "v7.4.0",
            ),
        )

        assertEquals(AppBuildVerificationStatus.DIGEST_MISMATCH, state.status)
        assertEquals("deadbeef", state.remoteApkSha256)
        assertTrue(state.summary.contains("build-metadata.json"))
    }

    @Test
    fun `installed release evidence requires both installed version and exact release tag`() {
        val evidence = AppUpdateCheckResult(
            isUpdateAvailable = false,
            currentVersion = "7.4.0",
            latestVersion = "7.4.0",
            releaseUrl = "https://example.com/release",
            releaseNotes = "",
            publishedAt = null,
            assets = emptyList(),
            message = "",
            releaseTag = "v7.4.0-hotfix.1",
        )

        assertEquals(false, isReleaseEvidenceForInstalledBuild(evidence, "7.4.0", "v7.4.0"))
        assertEquals(false, isReleaseEvidenceForInstalledBuild(evidence, "7.4.1", "v7.4.0-hotfix.1"))
        assertEquals(true, isReleaseEvidenceForInstalledBuild(evidence, "7.4.0", "v7.4.0-hotfix.1"))
    }

    @Test
    fun `resolveBuildFingerprintValue shortens sha256 for about screen`() {
        val value = resolveBuildFingerprintValue("0123456789abcdef0123456789abcdef")

        assertEquals("0123456789ab", value)
    }

    @Test
    fun `resolveBuildSourceValue uses provided fallback when commit is missing`() {
        val value = resolveBuildSourceValue(
            commitSha = "",
            fallback = "GitHub Release"
        )

        assertEquals("GitHub Release", value)
    }

    @Test
    fun `resolveBuildFingerprintSubtitle describes matched immutable release with attestation`() {
        val subtitle = resolveBuildFingerprintSubtitle(
            localApkSha256 = "feedbeef",
            remoteApkSha256 = "feedbeef",
            releaseIsImmutable = true,
            hasAttestation = true
        )

        assertEquals("SHA-256与GitHub Release一致；发布已锁定，并有provenance。", subtitle)
    }

    @Test
    fun `resolveVerificationDialogContent keeps full verification summary`() {
        val content = resolveVerificationDialogContent(
            label = "未验证",
            summary = "当前安装包缺少足够的发布侧证据，暂时无法核对源码与安装包是否一致。"
        )

        assertEquals("安装包来源验证", content.title)
        assertEquals("未验证", content.value)
        assertEquals("当前安装包缺少足够的发布侧证据，暂时无法核对源码与安装包是否一致。", content.body)
        assertEquals("查看证明", content.actionLabel)
    }

    @Test
    fun `resolveBuildSourceDialogContent keeps full build source subtitle`() {
        val content = resolveBuildSourceDialogContent(
            value = "GitHub Release",
            subtitle = "workflow #123456 · tag v7.4.0"
        )

        assertEquals("版本来源", content.title)
        assertEquals("GitHub Release", content.value)
        assertEquals("workflow #123456 · tag v7.4.0", content.body)
        assertEquals("查看来源", content.actionLabel)
    }

    @Test
    fun `resolveBuildFingerprintDialogContent includes full sha256 and subtitle`() {
        val content = resolveBuildFingerprintDialogContent(
            value = "49a40f9149e3",
            fullValue = "49a40f9149e31234567890abcdef1234567890abcdef1234567890abcdef1234",
            subtitle = "与当前 Release SHA-256 一致，但该 Release 发布内容仍可修改。"
        )

        assertEquals("SHA-256", content.title)
        assertEquals("49a40f9149e3", content.value)
        assertTrue(content.body.contains("49a40f9149e31234567890abcdef1234567890abcdef1234567890abcdef1234"))
        assertTrue(content.body.contains("与当前 Release SHA-256 一致，但该 Release 发布内容仍可修改。"))
        assertEquals("查看证明", content.actionLabel)
    }
}
