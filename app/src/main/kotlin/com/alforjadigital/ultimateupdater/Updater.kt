// SPDX-License-Identifier: GPL-3.0-or-later
package com.alforjadigital.ultimateupdater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

data class Installed(val version: String, val code: Long, val origin: Origin)

/** A downloaded file is not what the release says it is. */
class BadDownload : IOException()

/** Network, files and package manager. Blocking: never on the main thread. */
class Updater(private val context: Context) {
    private val packages = context.packageManager
    private val folder = File(context.cacheDir, "apk")

    fun installed(target: Target): Installed? = try {
        val info = packages.getPackageInfo(target.packageName, 0)
        val source = packages.getInstallSourceInfo(target.packageName)
        Installed(info.versionName.orEmpty(), info.longVersionCode, Origin(source.initiatingPackageName, source.installingPackageName))
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    fun newest(target: Target): Release? =
        Releases.newest(open("https://api.github.com/repos/${target.repo}/releases?per_page=20") { it.readBytes().decodeToString() }, target)

    /** Downloads [release] and checks its checksum, package, version and signature before anyone can install it. */
    fun download(target: Target, release: Release, progress: (Float) -> Unit): Uri {
        folder.deleteRecursively()
        if (!folder.mkdirs()) throw IOException("no folder")
        val file = File(folder, "${target.packageName}-${release.code}.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        open(release.url) { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    done += read
                    if (done > release.size) throw BadDownload()
                    output.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    progress(done.toFloat() / release.size)
                }
            }
        }
        val info = packages.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
        val good = hex(digest.digest()) == release.sha256 && info != null && info.packageName == target.packageName &&
            info.longVersionCode == release.code && certificates(info) == listOf(target.certificate)
        if (!good) {
            file.delete()
            throw BadDownload()
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        // The shell passes the permission on when it opens the installer, so it needs it first.
        for (reader in listOf("com.android.shell", Origin.SYSTEM_INSTALLER)) {
            context.grantUriPermission(reader, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return uri
    }

    fun hasSystemInstaller(): Boolean = try {
        packages.getPackageInfo(Origin.SYSTEM_INSTALLER, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun certificates(info: PackageInfo): List<String> =
        info.signingInfo?.apkContentsSigners.orEmpty().map { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private fun <T> open(url: String, read: (java.io.InputStream) -> T): T {
        val connection = URL(url).openConnection() as HttpsURLConnection
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.setRequestProperty("User-Agent", "UltimateUpdater")
        return try {
            if (connection.responseCode != HttpsURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 20_000
    }
}
