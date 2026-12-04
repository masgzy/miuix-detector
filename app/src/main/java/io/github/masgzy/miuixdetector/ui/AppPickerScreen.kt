package io.github.masgzy.miuixdetector.ui

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import io.github.masgzy.miuixdetector.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

private data class PickerApp(val packageName: String, val label: String, val isSystem: Boolean)

private fun toggleSelected(selected: SnapshotStateList<String>, packageName: String) {
    if (packageName in selected) selected.remove(packageName) else selected.add(packageName)
}

@Composable
fun AppPickerScreen(onBack: () -> Unit, onStartScan: (Set<String>) -> Unit) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    var showSystem by remember { mutableStateOf(true) }
    var apps by remember { mutableStateOf<List<PickerApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val selected = remember { mutableStateListOf<String>() }
    val query = rememberTextFieldState()
    val queryText = query.text.toString().trim().lowercase(Locale.ROOT)

    LaunchedEffect(Unit) {
        loading = true
        apps = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                pm.getInstalledApplications(0).map { ai ->
                    PickerApp(
                        packageName = ai.packageName,
                        label = runCatching { pm.getApplicationLabel(ai).toString() }
                            .getOrDefault(ai.packageName),
                        isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    )
                }.sortedBy { it.label.lowercase(Locale.ROOT) }
            }.getOrDefault(emptyList())
        }
        loading = false
    }

    val filtered = remember(apps, queryText, showSystem) {
        apps.filter { app ->
            (showSystem || !app.isSystem) &&
                (queryText.isEmpty() ||
                    app.label.lowercase(Locale.ROOT).contains(queryText) ||
                    app.packageName.lowercase(Locale.ROOT).contains(queryText))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = stringResource(R.string.picker_title),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (filtered.isNotEmpty() && filtered.all { it.packageName in selected }) {
                                selected.removeAll(filtered.map { it.packageName }.toSet())
                            } else {
                                selected.addAll(filtered.map { it.packageName }.filter { it !in selected })
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = stringResource(R.string.picker_toggle_all),
                        )
                    }
                    IconButton(onClick = { showSystem = !showSystem }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = stringResource(R.string.picker_show_system),
                            tint = if (showSystem) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            TextField(
                state = query,
                label = stringResource(R.string.picker_search),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (loading) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                        ) {
                            BasicComponent(
                                title = app.label,
                                summary = app.packageName,
                                startAction = {
                                    AppIcon(packageName = app.packageName, size = 36.dp)
                                },
                                endActions = {
                                    Checkbox(
                                        state = if (app.packageName in selected) ToggleableState.On else ToggleableState.Off,
                                        onClick = { toggleSelected(selected, app.packageName) },
                                    )
                                },
                                onClick = { toggleSelected(selected, app.packageName) },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.picker_selected_count, selected.size),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    Button(
                        onClick = { onStartScan(selected.toSet()) },
                        enabled = selected.isNotEmpty(),
                    ) {
                        Text(text = stringResource(R.string.picker_start))
                    }
                }
            }
        }
    }
}
