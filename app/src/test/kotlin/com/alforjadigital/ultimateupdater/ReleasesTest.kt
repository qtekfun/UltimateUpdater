// SPDX-License-Identifier: GPL-3.0-or-later
package com.alforjadigital.ultimateupdater

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReleasesTest {
    private val sum = "a".repeat(64)
    private val base = "https://github.com/qtekfun/UltimateMaps/releases/download"

    private fun asset(name: String, digest: String? = "sha256:$sum", url: String = "$base/x/$name") =
        """{"name":"$name","size":7,"digest":${digest?.let { "\"$it\"" }},"browser_download_url":"$url","extra":1}"""

    private fun release(tag: String, vararg assets: String, draft: Boolean = false) =
        """{"tag_name":"$tag","draft":$draft,"assets":[${assets.joinToString(",")}]}"""

    private fun newest(vararg releases: String) = Releases.newest(releases.joinToString(",", "[", "]"), Target.MAPS)

    @Test
    fun `the version code is the one the apps use`() {
        assertEquals(1_010_002L, Releases.codeOf("v1.1.0-rc.2"))
        assertEquals(1_010_099L, Releases.codeOf("1.1.0"))
        assertNull(Releases.codeOf("nightly"))
    }

    @Test
    fun `the highest version wins, whatever the order, and only the play build counts`() {
        val found = newest(
            release("v1.0.4", asset("M-1.0.4-play.apk")),
            release("v1.1.0-rc.10", asset("M-1.1.0-rc.10.apk"), asset("M-1.1.0-rc.10-play.apk"), asset("M-1.1.0-rc.10-play.apk.sha256")),
            release("v1.1.0-rc.9", asset("M-1.1.0-rc.9-play.apk")),
        )
        assertEquals(Release("1.1.0-rc.10", 1_010_010, "$base/x/M-1.1.0-rc.10-play.apk", sum, 7), found)
    }

    @Test
    fun `drafts, files without a checksum and files from elsewhere are ignored`() {
        assertNull(
            newest(
                release("v9.0.0", asset("M-play.apk"), draft = true),
                release("v8.0.0", asset("M-play.apk", digest = null)),
                release("v7.0.0", asset("M-play.apk", url = "https://example.com/M-play.apk")),
                release("v6.0.0", asset("M.apk")),
            ),
        )
    }

    @Test
    fun `only both installers together are good for the car`() {
        assertTrue(Origin(Origin.SYSTEM_INSTALLER, Origin.PLAY_STORE).acceptedByCar)
        assertFalse(Origin("com.android.shell", Origin.PLAY_STORE).acceptedByCar)
        assertFalse(Origin(Origin.SYSTEM_INSTALLER, null).acceptedByCar)
    }

    @Test
    fun `the privileged command only accepts a file of this app`() {
        val uri = "content://com.alforjadigital.ultimateupdater.files/apk/maps-1.1.0-rc.3.apk"
        assertTrue(InstallCommand.of(uri).orEmpty().contains(uri))
        assertNull(InstallCommand.of("content://media/external/file/1"))
        assertNull(InstallCommand.of("$uri; reboot"))
        assertNull(InstallCommand.of("content://com.alforjadigital.ultimateupdater.files/apk/../x.apk"))
    }
}
