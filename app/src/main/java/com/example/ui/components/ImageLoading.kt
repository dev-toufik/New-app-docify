package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Builds a downsampled Coil ImageRequest sized to the target thumbnail dimensions
 * so full-resolution scans are never decoded into RAM inside lists or grids.
 */
@Composable
fun rememberImageRequest(
    path: String?,
    widthDp: Dp = 140.dp,
    heightDp: Dp = 180.dp,
    cacheKeySuffix: String = ""
): ImageRequest? {
    val context = LocalContext.current
    val density = LocalDensity.current
    val widthPx = with(density) { widthDp.roundToPx().coerceIn(64, 1440) }
    val heightPx = with(density) { heightDp.roundToPx().coerceIn(64, 1920) }

    return remember(path, widthPx, heightPx, cacheKeySuffix) {
        if (path.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(File(path))
            .size(widthPx, heightPx)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .memoryCacheKey("${path}_${widthPx}x${heightPx}_$cacheKeySuffix")
            .crossfade(false)
            .build()
    }
}

private val shortDateFmt = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d", Locale.getDefault())
}

private val fullDateFmt = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
}

private val dateTimeFmt = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
}

fun formatShortDate(millis: Long): String =
    shortDateFmt.get()?.format(Date(millis)) ?: ""

fun formatFullDate(millis: Long): String =
    fullDateFmt.get()?.format(Date(millis)) ?: ""

fun formatDateTime(millis: Long): String =
    dateTimeFmt.get()?.format(Date(millis)) ?: ""
