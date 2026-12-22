// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.UpdatePlatform
import im.yunluo7.hikaria.platform.detectLinuxDistroHint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopBuildMetaTest {

    @Test
    fun generatedDesktopBuildInfoExposesVersion() {
        assertTrue(DesktopBuildInfo.VERSION_NAME.isNotBlank())
        assertTrue(
            DesktopBuildInfo.GIT_COMMIT_SHA.isEmpty() ||
                DesktopBuildInfo.GIT_COMMIT_SHA.matches(Regex("^[0-9a-fA-F]{7,40}$")),
        )
    }

    @Test
    fun detectLinuxDistroHintIdentifiesArchAndUbuntu() {
        assertEquals(
            "arch",
            detectLinuxDistroHint(
                platform = UpdatePlatform.LINUX,
                osReleaseContent = "NAME=\"Arch Linux\"\nID=arch\n",
            ),
        )
        assertEquals(
            "arch",
            detectLinuxDistroHint(
                platform = UpdatePlatform.LINUX,
                osReleaseContent = "NAME=\"CachyOS\"\nID=cachyos\nID_LIKE=arch\n",
            ),
        )
        assertEquals(
            "ubuntu",
            detectLinuxDistroHint(
                platform = UpdatePlatform.LINUX,
                osReleaseContent = "NAME=\"Ubuntu\"\nID=ubuntu\nID_LIKE=debian\n",
            ),
        )
        assertEquals(
            "",
            detectLinuxDistroHint(
                platform = UpdatePlatform.LINUX,
                osReleaseContent = "NAME=\"Fedora Linux\"\nID=fedora\n",
            ),
        )
        assertEquals(
            "",
            detectLinuxDistroHint(
                platform = UpdatePlatform.WINDOWS,
                osReleaseContent = "ID=arch",
            ),
        )
    }
}
