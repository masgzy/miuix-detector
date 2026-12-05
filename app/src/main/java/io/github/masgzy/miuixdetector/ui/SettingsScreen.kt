package io.github.masgzy.miuixdetector.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.masgzy.miuixdetector.R
import io.github.masgzy.miuixdetector.data.BadgeSize
import io.github.masgzy.miuixdetector.data.Confidence
import io.github.masgzy.miuixdetector.data.ScanStrategy
import io.github.masgzy.miuixdetector.util.Report
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val REPO_URL = "https://github.com/masgzy/miuix-detector"

@Composable
fun SettingsScreen(viewModel: ScanViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val config by viewModel.config.collectAsState()
    val state by viewModel.state.collectAsState()
    val normalizeVersion by viewModel.normalizeVersion.collectAsState()
    val badgeSize by viewModel.badgeSize.collectAsState()
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    // Bumped after "clear cache" so the entry count summary recomposes.
    var cacheVersion by remember { mutableIntStateOf(0) }
    val cacheEntries = remember(cacheVersion, config, state.scannedTotal) { viewModel.cacheSize }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = stringResource(R.string.settings_title),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                SmallTitle(text = stringResource(R.string.settings_scan_section))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    SwitchPreference(
                        checked = config.includeSystem,
                        onCheckedChange = viewModel::setIncludeSystem,
                        title = stringResource(R.string.settings_include_system),
                        summary = stringResource(R.string.settings_include_system_desc),
                    )
                    ItemDivider()
                    StrategyRow(
                        title = stringResource(R.string.strategy_dex),
                        summary = stringResource(R.string.strategy_dex_desc),
                        selected = config.strategy == ScanStrategy.DEX_ONLY,
                        onClick = { viewModel.setStrategy(ScanStrategy.DEX_ONLY) },
                    )
                    ItemDivider()
                    StrategyRow(
                        title = stringResource(R.string.strategy_balanced),
                        summary = stringResource(R.string.strategy_balanced_desc),
                        selected = config.strategy == ScanStrategy.BALANCED,
                        onClick = { viewModel.setStrategy(ScanStrategy.BALANCED) },
                    )
                    ItemDivider()
                    StrategyRow(
                        title = stringResource(R.string.strategy_full),
                        summary = stringResource(R.string.strategy_full_desc),
                        selected = config.strategy == ScanStrategy.FULL,
                        onClick = { viewModel.setStrategy(ScanStrategy.FULL) },
                    )
                    ItemDivider()
                    SwitchPreference(
                        checked = config.useCache,
                        onCheckedChange = viewModel::setCacheEnabled,
                        title = stringResource(R.string.settings_cache),
                        summary = stringResource(R.string.settings_cache_desc),
                    )
                    ItemDivider()
                    ArrowPreference(
                        title = stringResource(R.string.settings_clear_cache),
                        summary = stringResource(R.string.settings_clear_cache_desc, cacheEntries),
                        onClick = {
                            scope.launch {
                                viewModel.clearCache()
                                cacheVersion++
                                Toast.makeText(context, R.string.cache_cleared, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }

            item {
                SmallTitle(text = stringResource(R.string.settings_display_section))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    SwitchPreference(
                        checked = normalizeVersion,
                        onCheckedChange = viewModel::setNormalizeVersion,
                        title = stringResource(R.string.settings_normalize_version),
                        summary = stringResource(R.string.settings_normalize_version_desc),
                    )
                    ItemDivider()
                    BadgeSizeRow(
                        title = stringResource(R.string.badge_size_small),
                        previewSize = BadgeSize.SMALL,
                        selected = badgeSize == BadgeSize.SMALL,
                        onClick = { viewModel.setBadgeSize(BadgeSize.SMALL) },
                    )
                    ItemDivider()
                    BadgeSizeRow(
                        title = stringResource(R.string.badge_size_medium),
                        previewSize = BadgeSize.MEDIUM,
                        selected = badgeSize == BadgeSize.MEDIUM,
                        onClick = { viewModel.setBadgeSize(BadgeSize.MEDIUM) },
                    )
                    ItemDivider()
                    BadgeSizeRow(
                        title = stringResource(R.string.badge_size_large),
                        previewSize = BadgeSize.LARGE,
                        selected = badgeSize == BadgeSize.LARGE,
                        onClick = { viewModel.setBadgeSize(BadgeSize.LARGE) },
                    )
                }
            }

            item {
                SmallTitle(text = stringResource(R.string.settings_export_section))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    ArrowPreference(
                        title = stringResource(R.string.settings_export),
                        summary = stringResource(R.string.settings_export_desc),
                        onClick = {
                            if (state.scannedTotal == 0) {
                                Toast.makeText(
                                    context,
                                    R.string.export_nothing,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                scope.launch {
                                    // Report generation does file IO — keep it off the main thread.
                                    val file = withContext(Dispatchers.IO) {
                                        Report.writeReport(context, state, normalizeVersion)
                                    }
                                    file?.let {
                                        Report.shareFile(context, it, context.getString(R.string.share_via))
                                    }
                                }
                            }
                        },
                    )
                }
            }

            item {
                SmallTitle(text = stringResource(R.string.settings_about_section))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    val version = remember {
                        try {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName
                        } catch (e: Exception) {
                            "?"
                        }
                    }
                    BasicComponent(
                        title = stringResource(R.string.about_version),
                        summary = version ?: "?",
                    )
                    ItemDivider()
                    BasicComponent(
                        title = stringResource(R.string.about_license),
                        summary = stringResource(R.string.about_license_value),
                    )
                    ItemDivider()
                    ArrowPreference(
                        title = stringResource(R.string.about_source),
                        summary = REPO_URL.removePrefix("https://"),
                        onClick = { openUrl(context, REPO_URL) },
                    )
                    ItemDivider()
                    BasicComponent(
                        title = stringResource(R.string.about_miuix),
                        summary = stringResource(R.string.about_miuix_value),
                    )
                }
            }
        }
    }
}

@Composable
private fun StrategyRow(title: String, summary: String, selected: Boolean, onClick: () -> Unit) {
    BasicComponent(
        title = title,
        summary = summary,
        endActions = {
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                )
            }
        },
        onClick = onClick,
    )
}

/** Like [StrategyRow], but previews the badge size with a live CONFIRMED badge. */
@Composable
private fun BadgeSizeRow(title: String, previewSize: BadgeSize, selected: Boolean, onClick: () -> Unit) {
    BasicComponent(
        title = title,
        startAction = { ConfidenceBadge(confidence = Confidence.CONFIRMED, size = previewSize) },
        endActions = {
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                )
            }
        },
        onClick = onClick,
    )
}

private fun openUrl(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    }
}
