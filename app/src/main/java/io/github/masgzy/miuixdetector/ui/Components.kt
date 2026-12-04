package io.github.masgzy.miuixdetector.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import io.github.masgzy.miuixdetector.R
import io.github.masgzy.miuixdetector.data.BadgeSize
import io.github.masgzy.miuixdetector.data.Confidence
import io.github.masgzy.miuixdetector.util.Report
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Loads and renders an app icon in a rounded box (placeholder while loading). */
@Composable
fun AppIcon(packageName: String, size: Dp = 42.dp) {
    val context = LocalContext.current
    var image by remember(packageName) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(packageName) {
        withContext(Dispatchers.IO) {
            image = runCatching {
                context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
            }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.secondaryVariant),
        contentAlignment = Alignment.Center,
    ) {
        image?.let {
            Image(bitmap = it, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Size-aware CONFIRMED / SUSPECTED pill shown next to every result row. */
@Composable
fun ConfidenceBadge(confidence: Confidence, size: BadgeSize = BadgeSize.MEDIUM) {
    val (fontSize, height, padding) = when (size) {
        BadgeSize.SMALL -> Triple(11.sp, 20.dp, 3.dp)
        BadgeSize.MEDIUM -> Triple(13.sp, 26.dp, 6.dp)
        BadgeSize.LARGE -> Triple(15.sp, 32.dp, 8.dp)
    }
    when (confidence) {
        Confidence.CONFIRMED -> Badge(
            modifier = Modifier.defaultMinSize(minHeight = height),
            containerColor = MiuixTheme.colorScheme.primary,
        ) {
            Text(
                text = stringResource(R.string.badge_confirmed),
                modifier = Modifier.padding(horizontal = padding),
                color = MiuixTheme.colorScheme.onPrimary,
                fontSize = fontSize,
            )
        }
        Confidence.SUSPECTED -> Badge(
            modifier = Modifier.defaultMinSize(minHeight = height),
            containerColor = MiuixTheme.colorScheme.primaryVariant,
        ) {
            Text(
                text = stringResource(R.string.badge_suspected),
                modifier = Modifier.padding(horizontal = padding),
                color = MiuixTheme.colorScheme.onPrimaryVariant,
                fontSize = fontSize,
            )
        }
        Confidence.NONE -> Unit
    }
}

@Composable
fun signatureName(id: String): String {
    val context = LocalContext.current
    return Report.signatureName(context, id)
}

/** A thin separator line between rows inside a miuix Card. */
@Composable
fun ItemDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MiuixTheme.colorScheme.secondaryVariant),
    )
}
