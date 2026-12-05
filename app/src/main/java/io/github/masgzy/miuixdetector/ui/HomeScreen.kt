package io.github.masgzy.miuixdetector.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.masgzy.miuixdetector.R
import io.github.masgzy.miuixdetector.data.AppScanResult
import io.github.masgzy.miuixdetector.data.BadgeSize
import io.github.masgzy.miuixdetector.data.Confidence
import io.github.masgzy.miuixdetector.data.ScanConfig
import io.github.masgzy.miuixdetector.data.displayVersion
import io.github.masgzy.miuixdetector.ui.ScanViewModel.Phase
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun HomeScreen(
    state: ScanViewModel.UiState,
    config: ScanConfig,
    normalizeVersion: Boolean,
    badgeSize: BadgeSize,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPicker: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    Scaffold(
        topBar = {
            TopAppBar(
                title = stringResource(R.string.app_name),
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onOpenPicker) {
                        Icon(
                            painter = painterResource(R.drawable.ic_apps),
                            contentDescription = stringResource(R.string.picker_title),
                        )
                    }
                    IconButton(
                        onClick = onStartScan,
                        enabled = state.phase != Phase.SCANNING,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = stringResource(R.string.action_rescan),
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = stringResource(R.string.action_settings),
                        )
                    }
                },
            )
        },
    ) { padding ->
        when (state.phase) {
            Phase.IDLE -> IdleContent(padding, onStartScan, onOpenPicker)
            Phase.SCANNING -> ScanningContent(
                padding = padding,
                state = state,
                normalizeVersion = normalizeVersion,
                badgeSize = badgeSize,
                onCancelScan = onCancelScan,
                onOpenDetail = onOpenDetail,
            )
            Phase.DONE, Phase.CANCELLED -> ResultsContent(
                padding = padding,
                state = state,
                config = config,
                normalizeVersion = normalizeVersion,
                badgeSize = badgeSize,
                scrollBehavior = scrollBehavior,
                onOpenDetail = onOpenDetail,
                onStartScan = onStartScan,
            )
        }
    }
}

@Composable
private fun IdleContent(padding: PaddingValues, onStartScan: () -> Unit, onOpenPicker: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(padding)
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(96.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.empty_title),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            style = MiuixTheme.textStyles.headline1,
        )
        Spacer(Modifier.height(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = stringResource(R.string.empty_desc),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onStartScan) {
            Text(text = stringResource(R.string.empty_button))
        }
        Spacer(Modifier.height(8.dp))
        TextButton(
            text = stringResource(R.string.picker_pick_and_scan),
            onClick = onOpenPicker,
        )
    }
}

@Composable
private fun ScanningContent(
    padding: PaddingValues,
    state: ScanViewModel.UiState,
    normalizeVersion: Boolean,
    badgeSize: BadgeSize,
    onCancelScan: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .padding(padding)
            .fillMaxSize(),
    ) {
        // Compact live header: progress, counter, current app, cancel.
        LinearProgressIndicator(
            progress = if (state.total > 0) state.scanned.toFloat() / state.total else 0f,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.scanning, state.scanned, state.total),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (state.currentLabel.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.scanning_current, state.currentLabel),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onCancelScan) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.action_cancel),
                )
            }
        }
        // Detected apps stream in below while the scan is still running — no need
        // to wait for the sweep to finish to see the first hits.
        if (state.results.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                resultGroups(state.results, normalizeVersion, badgeSize, onOpenDetail)
            }
        }
    }
}

@Composable
private fun ResultsContent(
    padding: PaddingValues,
    state: ScanViewModel.UiState,
    config: ScanConfig,
    normalizeVersion: Boolean,
    badgeSize: BadgeSize,
    scrollBehavior: top.yukonga.miuix.kmp.basic.ScrollBehavior,
    onOpenDetail: (String) -> Unit,
    onStartScan: () -> Unit,
) {
    val query = rememberTextFieldState()
    val queryText = query.text.toString()
    val filtered = remember(state.results, queryText) {
        val q = queryText.trim().lowercase()
        if (q.isEmpty()) state.results
        else state.results.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }
    val stale = state.configUsed != null && state.configUsed != config
    val cleanCount = (state.scannedTotal - state.results.size).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .padding(padding)
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        if (state.results.isNotEmpty()) {
            TextField(
                state = query,
                label = stringResource(R.string.search_hint),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (stale) {
                item {
                    NoticeCard(
                        title = stringResource(R.string.stale_title),
                        description = stringResource(R.string.stale_desc),
                        actionText = stringResource(R.string.action_rescan),
                        onAction = onStartScan,
                    )
                }
            }
            if (state.error != null) {
                item {
                    NoticeCard(
                        title = state.error,
                        description = "",
                        actionText = stringResource(R.string.action_rescan),
                        onAction = onStartScan,
                    )
                }
            }
            if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(32.dp))
                        Text(
                            text = stringResource(
                                R.string.clean_summary,
                                maxOf(state.scannedTotal, state.results.size),
                            ),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onStartScan) {
                            Text(text = stringResource(R.string.action_rescan))
                        }
                    }
                }
            } else {
                resultGroups(filtered, normalizeVersion, badgeSize, onOpenDetail)
                if (cleanCount > 0) {
                    item {
                        Text(
                            text = stringResource(R.string.clean_summary, cleanCount),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Grouped CONFIRMED / SUSPECTED rows, shared by the results list and the live scan list. */
private fun LazyListScope.resultGroups(
    results: List<AppScanResult>,
    normalizeVersion: Boolean,
    badgeSize: BadgeSize,
    onOpenDetail: (String) -> Unit,
) {
    val confirmed = results.filter { it.confidence == Confidence.CONFIRMED }
    val suspected = results.filter { it.confidence == Confidence.SUSPECTED }
    if (confirmed.isNotEmpty()) {
        item { SmallTitle(text = stringResource(R.string.group_confirmed, confirmed.size)) }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                confirmed.forEachIndexed { index, result ->
                    if (index > 0) {
                        ItemDivider()
                    }
                    ResultRow(result = result, normalizeVersion = normalizeVersion, badgeSize = badgeSize, onOpenDetail = onOpenDetail)
                }
            }
        }
    }
    if (suspected.isNotEmpty()) {
        item { SmallTitle(text = stringResource(R.string.group_suspected, suspected.size)) }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                suspected.forEachIndexed { index, result ->
                    if (index > 0) {
                        ItemDivider()
                    }
                    ResultRow(result = result, normalizeVersion = normalizeVersion, badgeSize = badgeSize, onOpenDetail = onOpenDetail)
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(title: String, description: String, actionText: String, onAction: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (description.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onAction) {
            Text(text = actionText)
        }
    }
}

@Composable
private fun ResultRow(
    result: AppScanResult,
    normalizeVersion: Boolean,
    badgeSize: BadgeSize,
    onOpenDetail: (String) -> Unit,
) {
    val systemTag = stringResource(R.string.tag_system)
    val summary = buildString {
        append(result.packageName)
        val version = displayVersion(result.versionName, normalizeVersion)
        if (version.isNotEmpty()) append("  ·  ").append(version)
        if (result.isSystem) append("  ·  ").append(systemTag)
    }
    BasicComponent(
        title = result.label,
        summary = summary,
        startAction = {
            Row(modifier = Modifier.padding(end = 6.dp)) {
                AppIcon(packageName = result.packageName)
            }
        },
        endActions = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConfidenceBadge(confidence = result.confidence, size = badgeSize)
            }
        },
        onClick = { onOpenDetail(result.packageName) },
    )
}
