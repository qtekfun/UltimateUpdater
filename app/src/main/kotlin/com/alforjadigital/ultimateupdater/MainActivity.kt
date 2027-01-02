// SPDX-License-Identifier: GPL-3.0-or-later
package com.alforjadigital.ultimateupdater

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val model: UpdaterViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val actions = Actions(model::allow, ::openShizuku, model::check, model::install)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val shizuku by model.shizuku.state.collectAsStateWithLifecycle()
            MaterialTheme(colorScheme = colors()) {
                Surface(Modifier.fillMaxSize()) {
                    UpdaterScreen(state, shizuku, actions)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }

    private fun openShizuku() {
        val app = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        try {
            startActivity(app ?: Intent(Intent.ACTION_VIEW, "https://shizuku.rikka.app".toUri()))
        } catch (_: ActivityNotFoundException) {
            // Neither Shizuku nor a browser: the text on screen already says what is missing.
        }
    }
}

@Composable
private fun colors() =
    LocalContext.current.let { if (isSystemInDarkTheme()) dynamicDarkColorScheme(it) else dynamicLightColorScheme(it) }

@Composable
private fun UpdaterScreen(state: UiState, shizuku: ShizukuState, actions: Actions) {
    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.launcher_name), style = MaterialTheme.typography.headlineMedium)
        PermissionCard(state, shizuku, actions)
        SearchCard(state, actions)
        InstallCard(state, shizuku, actions)
        val browser = LocalUriHandler.current
        TextButton(
            // A phone may have no browser: then there is nothing to open.
            onClick = { val _ = runCatching { browser.openUri(SOURCE_URL) } },
        ) { Text(stringResource(R.string.source_code)) }
    }
}

private const val SOURCE_URL = "https://github.com/alforjadigital/UltimateUpdater"

private class Actions(val allow: () -> Unit, val openShizuku: () -> Unit, val check: () -> Unit, val install: () -> Unit)

@Composable
private fun StepCard(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun Problem(@StringRes text: Int?) {
    if (text != null) Text(stringResource(text), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun PermissionCard(state: UiState, shizuku: ShizukuState, actions: Actions) = StepCard(R.string.card_permissions) {
    Text(
        stringResource(
            when (shizuku) {
                ShizukuState.READY -> R.string.shizuku_ready
                ShizukuState.NOT_RUNNING -> R.string.shizuku_off
                ShizukuState.DENIED -> R.string.shizuku_denied
                ShizukuState.NEEDS_PERMISSION -> R.string.shizuku_will_ask
            },
        ),
    )
    when (shizuku) {
        ShizukuState.READY -> Unit
        ShizukuState.NEEDS_PERMISSION -> Button(actions.allow) { Text(stringResource(R.string.shizuku_allow)) }
        else -> Button(actions.openShizuku) { Text(stringResource(R.string.shizuku_open)) }
    }
    if (!state.systemInstaller) Problem(R.string.no_system_installer)
}

@Composable
private fun SearchCard(state: UiState, actions: Actions) = StepCard(R.string.card_search) {
    val now = state.installed
    Text(stringResource(R.string.app_maps), style = MaterialTheme.typography.titleMedium)
    Text(if (now == null) stringResource(R.string.not_installed) else stringResource(R.string.installed, now.version))
    if (now != null) Text(stringResource(if (now.origin.acceptedByCar) R.string.car_yes else R.string.car_no))
    val release = state.newest
    when {
        state.checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
        release == null -> Unit
        state.update -> {
            val size = Formatter.formatShortFileSize(LocalContext.current, release.size)
            Text(stringResource(R.string.available, release.version, size), fontWeight = FontWeight.Bold)
        }
        else -> Text(stringResource(R.string.up_to_date))
    }
    Problem(state.searchProblem)
    Button(actions.check, enabled = !state.checking && state.step == Step.IDLE) { Text(stringResource(R.string.check)) }
}

@Composable
private fun InstallCard(state: UiState, shizuku: ShizukuState, actions: Actions) = StepCard(R.string.card_install) {
    when (state.step) {
        Step.PERMISSION -> Text(stringResource(R.string.step_permission))
        Step.DOWNLOADING -> {
            Text(stringResource(R.string.step_download))
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
        }
        Step.INSTALLING -> Text(stringResource(R.string.step_install))
        Step.IDLE -> Text(
            stringResource(
                when {
                    state.done -> R.string.done
                    !state.pending -> R.string.nothing_to_install
                    shizuku != ShizukuState.READY -> R.string.permission_first
                    else -> R.string.install_explained
                },
            ),
        )
    }
    Problem(state.installProblem)
    Button(actions.install, enabled = state.pending && state.step == Step.IDLE && shizuku == ShizukuState.READY && state.systemInstaller) {
        Text(stringResource(if (state.pending && !state.update) R.string.reinstall else R.string.install))
    }
}
