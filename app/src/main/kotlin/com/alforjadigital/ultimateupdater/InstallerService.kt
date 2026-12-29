// SPDX-License-Identifier: GPL-3.0-or-later
package com.alforjadigital.ultimateupdater

import kotlin.system.exitProcess

/**
 * Runs inside Shizuku with the rights of adb. It can do one thing: open the system's own installer on a file of this app, saying that
 * it comes from the Play Store. The installer still asks the user. It must be the installer that installs, not a `pm install`:
 * Android Auto also looks at who started the installation, and rejects the shell.
 */
class InstallerService : IInstaller.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    override fun open(uri: String): String? {
        val command = InstallCommand.of(uri) ?: return "bad uri"
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        // `am` reports most errors in its output and still ends with 0.
        return output.trim().takeIf { process.waitFor() != 0 || "Error" in it || "Exception" in it }
    }
}

object InstallCommand {
    private val OURS = Regex("""content://com\.alforjadigital\.ultimateupdater\.files/apk/[A-Za-z0-9._-]+\.apk""")

    fun of(uri: String): List<String>? {
        if (!OURS.matches(uri)) return null
        return listOf(
            "am", "start",
            "-a", "android.intent.action.INSTALL_PACKAGE",
            "-p", Origin.SYSTEM_INSTALLER,
            "--grant-read-uri-permission",
            "-d", uri,
            "-t", "application/vnd.android.package-archive",
            "--es", "android.intent.extra.INSTALLER_PACKAGE_NAME", Origin.PLAY_STORE,
            "--ez", "android.intent.extra.NOT_UNKNOWN_SOURCE", "true",
        )
    }
}
