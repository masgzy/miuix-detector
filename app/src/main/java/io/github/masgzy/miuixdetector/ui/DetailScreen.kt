package io.github.masgzy.miuixdetector.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.masgzy.miuixdetector.R
import io.github.masgzy.miuixdetector.data.AppScanResult
import io.github.masgzy.miuixdetector.data.BadgeSize
import io.github.masgzy.miuixdetector.data.SignatureHit
import io.github.masgzy.miuixdetector.data.displayVersion
import io.github.masgzy.miuixdetector.util.Report
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun DetailScreen(
    packageName: String,
    state: ScanViewModel.UiState,
    normalizeVersion: Boolean,
    badgeSize: BadgeSize,
    onBack: () -> Unit,
    onRescan: (String, (AppScanResult?) -> Unit) -> Unit,
) {
    val result = state.results.find { it.packageName == packageName }
    if (result == null) {
        // The app is no longer in the detected list (e.g. it was rescanned clean).
        LaunchedEffect(packageName) { onBack() }
        return
    }
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    var rescanning by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = result.label,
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
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(packageName = result.packageName, size = 56.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                text = result.label,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = result.packageName,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            ConfidenceBadge(confidence = result.confidence, size = badgeSize)
                        }
                    }
                }
            }

            item { SmallTitle(text = stringResource(R.string.section_features)) }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    if (result.hits.isEmpty()) {
                        Text(
                            text = stringResource(R.string.not_available),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        result.hits.forEachIndexed { index, hit ->
                            if (index > 0) {
                                ItemDivider()
                            }
                            BasicComponent(
                                title = signatureName(hit.signatureId),
                                summary = hitSummaryText(hit),
                            )
                        }
                    }
                }
            }

            item { SmallTitle(text = stringResource(R.string.section_apk)) }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    val version = displayVersion(result.versionName, normalizeVersion).ifEmpty { "?" }
                    InfoRow(
                        label = stringResource(R.string.field_version),
                        value = "$version (${result.versionCode})",
                    )
                    ItemDivider()
                    InfoRow(
                        label = stringResource(R.string.field_min_sdk),
                        value = if (result.minSdk > 0) result.minSdk.toString()
                        else stringResource(R.string.not_available),
                    )
                    ItemDivider()
                    InfoRow(
                        label = stringResource(R.string.field_target_sdk),
                        value = result.targetSdk.toString(),
                    )
                    ItemDivider()
                    InfoRow(
                        label = stringResource(R.string.field_installer),
                        value = result.installer ?: stringResource(R.string.not_available),
                    )
                    ItemDivider()
                    InfoRow(
                        label = stringResource(R.string.field_installed_on),
                        value = Report.formatTime(context, result.firstInstallTime),
                    )
                    ItemDivider()
                    InfoRow(
                        label = stringResource(R.string.field_updated_on),
                        value = Report.formatTime(context, result.lastUpdateTime),
                    )
                    ItemDivider()
                    InfoRow(
                        label = stringResource(R.string.field_apk_path),
                        value = result.apkPath ?: stringResource(R.string.not_available),
                    )
                    ItemDivider()
                    InfoRow(
                        label = stringResource(R.string.field_apk_size),
                        value = Report.formatBytes(context, result.apkSizeBytes),
                    )
                    ItemDivider()
                    InfoRow(
                        label = stringResource(R.string.field_splits),
                        value = result.splitCount.toString(),
                    )
                    ItemDivider()
                    InfoRow(
                        label = stringResource(R.string.field_scan_time),
                        value = "${result.scanMillis} ms",
                    )
                }
            }

            item { SmallTitle(text = stringResource(R.string.section_actions)) }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    ArrowPreference(
                        title = stringResource(R.string.action_rescan_app),
                        enabled = !rescanning,
                        onClick = {
                            rescanning = true
                            onRescan(result.packageName) { rescanning = false }
                        },
                    )
                    ItemDivider()
                    ArrowPreference(
                        title = stringResource(R.string.action_share_detail),
                        onClick = {
                            Report.shareText(
                                context,
                                Report.detailText(context, result, normalizeVersion),
                                context.getString(R.string.action_share),
                            )
                        },
                    )
                }
            }
        }
    }
}

/** "×N in files" — with up to 12 sample key names appended for the group-key hit. */
@Composable
private fun hitSummaryText(hit: SignatureHit): String {
    val files = hit.files.keys.joinToString(", ")
    return if (hit.samples.isEmpty()) {
        stringResource(R.string.hit_summary, hit.total, files)
    } else {
        stringResource(R.string.hit_summary_samples, hit.total, files, hit.samples.joinToString(", "))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    BasicComponent(
        title = label,
        summary = value,
    )
}
