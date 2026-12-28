// SPDX-License-Identifier: GPL-3.0-or-later
package com.alforjadigital.ultimateupdater

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuState { NOT_RUNNING, NEEDS_PERMISSION, DENIED, READY }

class ShizukuGate(context: Context) {
    private val current = MutableStateFlow(ShizukuState.NOT_RUNNING)
    val state: StateFlow<ShizukuState> = current

    private val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, InstallerService::class.java.name))
        .daemon(false).processNameSuffix("installer").tag("installer").version(1)

    private val received = Shizuku.OnBinderReceivedListener { refresh() }
    private val dead = Shizuku.OnBinderDeadListener {
        refresh()
        answer?.complete(Unit)
    }
    private var answer: CompletableDeferred<Unit>? = null
    private val answered = Shizuku.OnRequestPermissionResultListener { _, _ ->
        refresh()
        answer?.complete(Unit)
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(answered)
        refresh()
    }

    fun close() {
        Shizuku.removeBinderReceivedListener(received)
        Shizuku.removeBinderDeadListener(dead)
        Shizuku.removeRequestPermissionResultListener(answered)
    }

    fun refresh() {
        current.value = try {
            when {
                !Shizuku.pingBinder() || Shizuku.isPreV11() -> ShizukuState.NOT_RUNNING
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuState.READY
                Shizuku.shouldShowRequestPermissionRationale() -> ShizukuState.DENIED
                else -> ShizukuState.NEEDS_PERMISSION
            }
        } catch (_: IllegalStateException) {
            // The connection exists a moment before Shizuku accepts this app: [received] looks again when it does.
            ShizukuState.NOT_RUNNING
        }
    }

    /** Shows Shizuku's own question when it is still unanswered, and waits for the answer. */
    suspend fun ensureReady(): Boolean {
        refresh()
        if (current.value == ShizukuState.NEEDS_PERMISSION) {
            val asked = CompletableDeferred<Unit>().also { answer = it }
            Shizuku.requestPermission(1)
            asked.await()
        }
        return current.value == ShizukuState.READY
    }

    /** Opens the system installer on [uri]. Returns null, or what went wrong. */
    suspend fun open(uri: Uri): String? {
        val connected = CompletableDeferred<IInstaller>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                connected.complete(IInstaller.Stub.asInterface(binder))
            }

            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        Shizuku.bindUserService(args, connection)
        try {
            val service = withTimeoutOrNull(BIND_MILLIS) { connected.await() } ?: return "timeout"
            return withContext(Dispatchers.IO) { service.open(uri.toString()) }
        } finally {
            Shizuku.unbindUserService(args, connection, true)
        }
    }

    private companion object {
        const val BIND_MILLIS = 15_000L
    }
}
