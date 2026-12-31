package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.ScanPage
import com.example.ui.theme.StudioGlassPill
import com.example.ui.theme.StudioVoid
import kotlinx.coroutines.launch
import java.io.File

/**
 * Full-screen PDF & Page Viewer with pinch/double-tap zoom, fit-to-width reset,
 * thumbnail jump strip, bookmarks, rotate, markup, signature, copy OCR, share, and print.
 */
@Composable
fun PagePreviewScreen(
    pages: List<ScanPage>,
    initialIndex: Int,
    onEditPage: (ScanPage) -> Unit,
    onRotatePage: (ScanPage) -> Unit = {},
    onToggleBookmark: (ScanPage) -> Unit = {},
    onMarkupPage: (ScanPage) -> Unit = {},
    onSignPage: (ScanPage) -> Unit = {},
    onCopyOcr: (String) -> Unit = {},
    onSharePdf: () -> Unit = {},
    onPrintPdf: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val ordered = remember(pages) { pages.sortedBy { it.orderIndex } }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (ordered.size - 1).coerceAtLeast(0)),
        pageCount = { ordered.size }
    )
    val thumbListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showChrome by remember { mutableStateOf(true) }

    LaunchedEffect(pagerState.currentPage) {
        if (ordered.isNotEmpty()) {
            runCatching { thumbListState.animateScrollToItem(pagerState.currentPage) }
        }
    }

    val currentPage = ordered.getOrNull(pagerState.currentPage)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid)
    ) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { pageIdx ->
            val page = ordered[pageIdx]
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { showChrome = !showChrome },
                            onDoubleTap = {
                                if (scale > 1.1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.2f
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4.5f)
                            scale = newScale
                            offset = if (newScale > 1.02f) offset + pan else Offset.Zero
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = File(page.processedImagePath),
                    contentDescription = "Page ${pageIdx + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 72.dp)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            }
        }

        // Top floating Liquid Glass controls
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StudioGlassPill(shape = CircleShape) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                }
                StudioGlassPill {
                    Text(
                        text = if (ordered.isEmpty()) "Preview" else "Page ${pagerState.currentPage + 1} of ${ordered.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
                if (currentPage != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioGlassPill(shape = CircleShape) {
                            IconButton(onClick = { onToggleBookmark(currentPage) }) {
                                Icon(
                                    imageVector = if (currentPage.isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = "Bookmark page",
                                    tint = if (currentPage.isBookmarked) com.example.ui.theme.ScannerAccentLight else Color.White
                                )
                            }
                        }
                        StudioGlassPill(shape = CircleShape) {
                            IconButton(onClick = onPrintPdf) {
                                Icon(Icons.Outlined.Print, contentDescription = "Print PDF", tint = Color.White)
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.size(48.dp))
                }
            }
        }

        // Bottom thumbnail strip + quick action toolbar
        AnimatedVisibility(
            visible = showChrome && currentPage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (ordered.size > 1) {
                    LazyRow(
                        state = thumbListState,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(ordered, key = { _, p -> p.id }) { idx, page ->
                            val active = idx == pagerState.currentPage
                            Box(
                                modifier = Modifier
                                    .height(58.dp)
                                    .aspectRatio(0.75f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        width = if (active) 2.dp else 1.dp,
                                        color = if (active) com.example.ui.theme.ScannerAccentLight else Color.White.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                            ) {
                                val thumbReq = com.example.ui.components.rememberImageRequest(page.processedImagePath, 48.dp, 64.dp)
                                AsyncImage(
                                    model = thumbReq,
                                    contentDescription = "Jump to page ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (page.isBookmarked) {
                                    Icon(
                                        Icons.Rounded.Bookmark,
                                        contentDescription = "Bookmarked",
                                        tint = com.example.ui.theme.ScannerAccentLight,
                                        modifier = Modifier.size(14.dp).align(Alignment.TopEnd).padding(2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                currentPage?.let { page ->
                    StudioGlassPill(modifier = Modifier.padding(horizontal = 12.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onEditPage(page) }) {
                                Icon(Icons.Outlined.Crop, contentDescription = "Crop or enhance", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { onRotatePage(page) }) {
                                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate page", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { onMarkupPage(page) }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Markup page", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { onSignPage(page) }) {
                                Icon(Icons.Outlined.Draw, contentDescription = "Sign page", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            if (page.ocrText.isNotBlank()) {
                                IconButton(onClick = { onCopyOcr(page.ocrText) }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy OCR text", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            IconButton(onClick = onSharePdf) {
                                Icon(Icons.Outlined.IosShare, contentDescription = "Share PDF", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
