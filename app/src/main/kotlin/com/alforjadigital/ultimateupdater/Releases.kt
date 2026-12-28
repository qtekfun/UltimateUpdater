// SPDX-License-Identifier: GPL-3.0-or-later
package com.alforjadigital.ultimateupdater

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An app this updater looks after. */
data class Target(
    val repo: String,
    val packageName: String,
    /** The end of the file name that tells this build from the others of the same release. */
    val suffix: String,
    /** SHA-256 of the certificate every release is signed with. */
    val certificate: String,
) {
    companion object {
        val MAPS = Target(
            repo = "qtekfun/UltimateMaps",
            packageName = "com.alforjadigital.ultimatemaps.play",
            suffix = "-play.apk",
            certificate = "3d6fcda74644ca3d45635f4082ee56ecc386c3cf3d69a3ec081e9821ec48bdf8",
        )
    }
}

data class Release(val version: String, val code: Long, val url: String, val sha256: String, val size: Long)

/** Who Android says installed an app. Android Auto shows a navigation app only when both are these. */
data class Origin(val initiating: String?, val installing: String?) {
    val acceptedByCar get() = initiating == SYSTEM_INSTALLER && installing == PLAY_STORE

    companion object {
        const val SYSTEM_INSTALLER = "com.google.android.packageinstaller"
        const val PLAY_STORE = "com.android.vending"
    }
}

object Releases {
    @Serializable
    private data class Item(
        @SerialName("tag_name") val tag: String,
        val draft: Boolean = false,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private data class Asset(
        val name: String,
        val size: Long,
        val digest: String? = null,
        @SerialName("browser_download_url") val url: String,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val version = Regex("""v?(\d+)\.(\d+)\.(\d+)(?:-rc\.?(\d+))?""")
    private val sha256 = Regex("sha256:([0-9a-f]{64})")

    /** The newest release (test versions included) with the build of [target] and its checksum. */
    fun newest(body: String, target: Target): Release? = json.decodeFromString<List<Item>>(body).filterNot { it.draft }.mapNotNull { item ->
        val code = codeOf(item.tag) ?: return@mapNotNull null
        val asset = item.assets.singleOrNull { it.name.endsWith(target.suffix) } ?: return@mapNotNull null
        val sum = asset.digest?.let(sha256::matchEntire)?.groupValues?.get(1) ?: return@mapNotNull null
        if (!asset.url.startsWith("https://github.com/${target.repo}/releases/download/")) return@mapNotNull null
        Release(item.tag.removePrefix("v"), code, asset.url, sum, asset.size)
    }.maxByOrNull { it.code }

    /** The version code our apps derive from their version: 1.2.3-rc.4 is 1020304, and a final version ends in 99. */
    fun codeOf(tag: String): Long? {
        val (major, minor, patch, rc) = version.matchEntire(tag)?.destructured ?: return null
        val base = major.toLong() * 10_000 + minor.toLong() * 100 + patch.toLong()
        return base * 100 + (rc.toLongOrNull() ?: 99)
    }
}
