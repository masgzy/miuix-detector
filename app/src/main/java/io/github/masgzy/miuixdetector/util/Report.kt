package io.github.masgzy.miuixdetector.util

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.core.content.FileProvider
import io.github.masgzy.miuixdetector.R
import io.github.masgzy.miuixdetector.data.AppScanResult
import io.github.masgzy.miuixdetector.data.Confidence
import io.github.masgzy.miuixdetector.data.ScanConfig
import io.github.masgzy.miuixdetector.data.ScanStrategy
import io.github.masgzy.miuixdetector.data.SignatureHit
import io.github.masgzy.miuixdetector.data.displayVersion
import io.github.masgzy.miuixdetector.ui.ScanViewModel
import java.io.File
import java.util.Date

/** Builds and shares text reports (single app or whole scan). */
object Report {

    /** Display name of a signature id; `N/A` for ids that no longer exist. */
    fun signatureName(context: Context, id: String): String = context.getString(
        when (id) {
            "author_ref" -> R.string.sig_author_ref
            "glass_shader_keys" -> R.string.sig_glass_shader
            "nav_metadata_keys" -> R.string.sig_nav_keys
            "repo_url" -> R.string.sig_repo_url
            "pkg_slashed" -> R.string.sig_pkg_slashed
            "pkg_dotted" -> R.string.sig_pkg_dotted
            "compose_group_keys" -> R.string.sig_compose_keys
            "dex_descriptor" -> R.string.sig_dex_descriptor
            "blend_shader_keys" -> R.string.sig_blend_shader
            "edge_stroke_shader" -> R.string.sig_edge_stroke
            else -> R.string.not_available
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
            ScanStrategy.DEX_ONLY -> R.string.strategy_dex
            ScanStrategy.BALANCED -> R.string.strategy_balanced
            ScanStrategy.FULL -> R.string.strategy_full
        }
    )

    fun formatTime(context: Context, millis: Long): String {
        if (millis <= 0) return context.getString(R.string.not_available)
        val date = Date(millis)
        return DateFormat.getMediumDateFormat(context).format(date) +
            " " + DateFormat.getTimeFormat(context).format(date)
    }

    fun formatBytes(context: Context, bytes: Long): String =
        Formatter.formatShortFileSize(context, bytes)

    private fun hitLine(context: Context, hit: SignatureHit): String {
        val line = context.getString(
            R.string.hit_summary,
            hit.total,
            hit.files.keys.joinToString(", "),
        )
        if (hit.samples.isEmpty()) return line
        return line + " · " + hit.samples.joinToString(", ")
    }

    fun detailText(context: Context, result: AppScanResult, normalizeVersion: Boolean): String {
        val sb = StringBuilder()
        sb.append(context.getString(R.string.report_title)).append("\n\n")
        sb.append(context.getString(R.string.field_package)).append(": ").append(result.packageName).append('\n')
        val version = displayVersion(result.versionName, normalizeVersion).ifEmpty { "?" }
        sb.append(context.getString(R.string.field_version)).append(": ")
            .append(version).append(" (").append(result.versionCode).append(")").append('\n')
        sb.append(context.getString(R.string.field_confidence)).append(": ")
            .append(confidenceName(context, result.confidence)).append('\n')
        sb.append(context.getString(R.string.field_apk_path)).append(": ")
            .append(result.apkPath ?: "?").append('\n')
        sb.append(context.getString(R.string.field_apk_size)).append(": ")
            .append(formatBytes(context, result.apkSizeBytes)).append("\n\n")
        sb.append(context.getString(R.string.section_features)).append('\n')
        if (result.hits.isEmpty()) {
            sb.append("  - ").append(context.getString(R.string.not_available)).append('\n')
        } else {
            result.hits.forEach { hit ->
                sb.append("  - ").append(signatureName(context, hit.signatureId))
                    .append(' ').append(hitLine(context, hit)).append('\n')
            }
        }
        return sb.toString()
    }

    fun fullReport(context: Context, state: ScanViewModel.UiState, normalizeVersion: Boolean): String {
        val configUsed = state.configUsed ?: return ""
        val sb = StringBuilder()
        sb.append(context.getString(R.string.report_title)).append('\n')
        sb.append(context.getString(R.string.report_generated, formatTime(context, System.currentTimeMillis()))).append('\n')
        sb.append(context.getString(R.string.report_strategy, strategyName(context, configUsed))).append('\n')
        sb.append(context.getString(R.string.report_scope, scopeName(context, state))).append('\n')
        sb.append(
            context.getString(
                R.string.report_summary,
                maxOf(state.scannedTotal, state.results.size),
                state.results.size,
            )
        ).append("\n\n")
        for (result in state.results) {
            val confidence = confidenceName(context, result.confidence)
            val version = displayVersion(result.versionName, normalizeVersion).ifEmpty { "?" }
            sb.append("[").append(confidence).append("] ").append(result.label)
                .append(" (").append(result.packageName).append(") ").append(version).append('\n')
            result.hits.forEach { hit ->
                sb.append("  - ").append(signatureName(context, hit.signatureId))
                    .append(' ').append(hitLine(context, hit)).append('\n')
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun scopeName(context: Context, state: ScanViewModel.UiState): String {
        if (state.selectedCount > 0) {
            return context.getString(R.string.report_scope_selected, state.selectedCount)
        }
        val configUsed = state.configUsed
        return context.getString(
            if (configUsed == null || !configUsed.includeSystem) R.string.report_scope_user
            else R.string.report_scope_all
        )
    }

    fun writeReport(context: Context, state: ScanViewModel.UiState, normalizeVersion: Boolean): File? {
        val text = fullReport(context, state, normalizeVersion)
        if (text.isBlank()) return null
        val dir = File(context.cacheDir, "exports")
        dir.mkdirs()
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
