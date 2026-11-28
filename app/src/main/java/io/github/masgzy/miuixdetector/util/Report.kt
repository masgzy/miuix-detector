package io.github.masgzy.miuixdetector.util

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.core.content.FileProvider
import io.github.masgzy.miuixdetector.R
import io.github.masgzy.miuixdetector.data.AppScanResult
import io.github.masgzy.miuixdetector.data.Confidence
import io.github.masgzy.miuixdetector.data.ScanConfig
import io.github.masgzy.miuixdetector.engine.Signatures
import io.github.masgzy.miuixdetector.ui.ScanViewModel
import java.io.File
import java.util.Date

/** Builds and shares text reports (single app or whole scan). */
object Report {

    fun signatureName(context: Context, id: String): String = context.getString(
        when (id) {
            Signatures.ID_DEX_DESCRIPTOR -> R.string.sig_dex_descriptor
            Signatures.ID_PKG_SLASHED -> R.string.sig_pkg_slashed
            Signatures.ID_PKG_DOTTED -> R.string.sig_pkg_dotted
            Signatures.ID_NAV_KEYS -> R.string.sig_nav_keys
            Signatures.ID_BLEND_SHADER -> R.string.sig_blend_shader
            Signatures.ID_GLASS_SHADER -> R.string.sig_glass_shader
            Signatures.ID_EDGE_STROKE -> R.string.sig_edge_stroke
            Signatures.ID_REPO_URL -> R.string.sig_repo_url
            else -> R.string.sig_generic
        }
    )

    private fun confidenceName(context: Context, confidence: Confidence): String = context.getString(
        when (confidence) {
            Confidence.CONFIRMED -> R.string.badge_confirmed
            Confidence.SUSPECTED -> R.string.badge_suspected
            Confidence.NONE -> R.string.not_available
        }
    )

    private fun strategyName(context: Context, config: ScanConfig): String = context.getString(
        when (config.strategy) {
            io.github.masgzy.miuixdetector.data.ScanStrategy.DEX_ONLY -> R.string.strategy_dex
            io.github.masgzy.miuixdetector.data.ScanStrategy.BALANCED -> R.string.strategy_balanced
            io.github.masgzy.miuixdetector.data.ScanStrategy.FULL -> R.string.strategy_full
        }
    )

    fun formatTime(context: Context, millis: Long): String =
        if (millis <= 0) context.getString(R.string.not_available)
        else DateFormat.getMediumDateFormat(context).format(Date(millis)) + " " +
            DateFormat.getTimeFormat(context).format(Date(millis))

    fun formatBytes(context: Context, bytes: Long): String =
        android.text.format.Formatter.formatShortFileSize(context, bytes)

    fun detailText(context: Context, result: AppScanResult): String = buildString {
        appendLine(context.getString(R.string.report_title))
        appendLine()
        appendLine("${context.getString(R.string.field_package)}: ${result.packageName}")
        appendLine("${context.getString(R.string.field_version)}: ${result.versionName ?: "?"} (${result.versionCode})")
        appendLine("${context.getString(R.string.field_confidence)}: ${confidenceName(context, result.confidence)}")
        appendLine("${context.getString(R.string.field_apk_path)}: ${result.apkPath ?: "?"}")
        appendLine("${context.getString(R.string.field_apk_size)}: ${formatBytes(context, result.apkSizeBytes)}")
        appendLine()
        appendLine(context.getString(R.string.section_features))
        if (result.hits.isEmpty()) {
            appendLine("  - ${context.getString(R.string.not_available)}")
        } else {
            result.hits.forEach { hit ->
                appendLine(
                    "  - ${signatureName(context, hit.signatureId)} ${context.getString(
                        R.string.hit_summary,
                        hit.total,
                        hit.files.keys.joinToString(", "),
                    )}",
                )
            }
        }
    }

    fun fullReport(context: Context, state: ScanViewModel.UiState): String = buildString {
        val config = state.configUsed ?: return ""
        appendLine(context.getString(R.string.report_title))
        appendLine(
            context.getString(
                R.string.report_generated,
                formatTime(context, System.currentTimeMillis()),
            )
        )
        appendLine(context.getString(R.string.report_strategy, strategyName(context, config)))
        appendLine(
            context.getString(
                R.string.report_scope,
                context.getString(
                    if (config.includeSystem) R.string.report_scope_all else R.string.report_scope_user
                ),
            )
        )
        appendLine(
            context.getString(
                R.string.report_summary,
                maxOf(state.scannedTotal, state.results.size),
                state.results.size,
            )
        )
        appendLine()
        state.results.forEach { result ->
            appendLine(
                "[${confidenceName(context, result.confidence)}] ${result.label} (${result.packageName})" +
                    " v${result.versionName ?: "?"}",
            )
            result.hits.forEach { hit ->
                appendLine(
                    "  - ${signatureName(context, hit.signatureId)} ${context.getString(
                        R.string.hit_summary,
                        hit.total,
                        hit.files.keys.joinToString(", "),
                    )}",
                )
            }
            appendLine()
        }
    }

    /** Writes the full report into the cache exports dir and returns the file. */
    fun writeReport(context: Context, state: ScanViewModel.UiState): File? {
        val text = fullReport(context, state)
        if (text.isBlank()) return null
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "miuix-detector-report-${System.currentTimeMillis()}.txt")
        file.writeText(text)
        return file
    }

    fun shareText(context: Context, text: String, chooserTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun shareFile(context: Context, file: File, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
