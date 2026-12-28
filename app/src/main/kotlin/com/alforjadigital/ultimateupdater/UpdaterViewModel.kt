// SPDX-License-Identifier: GPL-3.0-or-later
package com.alforjadigital.ultimateupdater

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Step { IDLE, PERMISSION, DOWNLOADING, INSTALLING }

data class UiState(
    val installed: Installed? = null,
    val newest: Release? = null,
    val checking: Boolean = false,
    val step: Step = Step.IDLE,
    /** 0 to 1 while downloading. */
    val progress: Float = 0f,
    /** The version code being installed: when it shows up as installed, the update worked. */
    val expected: Long? = null,
    val done: Boolean = false,
    val systemInstaller: Boolean = true,
    @param:StringRes val searchProblem: Int? = null,
    @param:StringRes val installProblem: Int? = null,
) {
    /** There is a newer version than the installed one. */
    val update: Boolean get() = newest != null && (installed == null || installed.code < newest.code)

    /** The newest version is worth installing: it is newer, or the installed one was put there in a way the car rejects. */
    val pending: Boolean get() = update || (newest != null && installed?.code == newest.code && !installed.origin.acceptedByCar)
}

class UpdaterViewModel(app: Application) : AndroidViewModel(app) {
    private val target = Target.MAPS
    private val updater = Updater(app)
    val shizuku = ShizukuGate(app)

    private val current = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = current

    init {
        check()
    }

    override fun onCleared() = shizuku.close()

    /** Every time the screen is shown, also when coming back from the installer. */
    fun refresh() {
        shizuku.refresh()
        viewModelScope.launch {
            val (now, installer) = withContext(Dispatchers.IO) { updater.installed(target) to updater.hasSystemInstaller() }
            current.update {
                val arrived = it.expected != null && now?.code == it.expected && now.origin.acceptedByCar
                it.copy(installed = now, systemInstaller = installer, done = it.done || arrived, expected = if (arrived) null else it.expected)
            }
        }
    }

    /** Shows Shizuku's own permission question. */
    fun allow() {
        viewModelScope.launch { attempt(R.string.problem_installer) { shizuku.ensureReady() } }
    }

    fun check() {
        if (current.value.checking) return
        current.update { it.copy(checking = true, searchProblem = null, done = false) }
        viewModelScope.launch {
            val found = attempt(R.string.problem_network) { withContext(Dispatchers.IO) { updater.newest(target) } }
            current.update { it.copy(checking = false, newest = found ?: it.newest) }
        }
    }

    /** The whole update, after the user's tap: Shizuku's permission, the download with its checks, and the system installer. */
    fun install() {
        val release = current.value.newest ?: return
        if (current.value.step != Step.IDLE) return
        current.update { it.copy(step = Step.PERMISSION, progress = 0f, installProblem = null, done = false) }
        viewModelScope.launch {
            try {
                if (attempt(R.string.problem_installer) { shizuku.ensureReady() } != true) return@launch
                current.update { it.copy(step = Step.DOWNLOADING) }
                val file = attempt(R.string.problem_download) {
                    withContext(Dispatchers.IO) { updater.download(target, release) { done -> current.update { it.copy(progress = done) } } }
                } ?: return@launch
                current.update { it.copy(step = Step.INSTALLING, expected = release.code) }
                val answer = attempt(R.string.problem_installer) { shizuku.open(file).orEmpty() } ?: return@launch
                if (answer.isNotEmpty()) current.update { it.copy(installProblem = R.string.problem_installer) }
            } finally {
                current.update { it.copy(step = Step.IDLE) }
            }
        }
    }

    // Any failure here (network, files, Shizuku going away) ends in a message and can be tried again.
    private suspend fun <T> attempt(@StringRes problem: Int, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        current.update {
            if (problem == R.string.problem_network) it.copy(searchProblem = problem)
            else it.copy(installProblem = if (e is BadDownload) R.string.problem_bad_file else problem)
        }
        null
    }
}
