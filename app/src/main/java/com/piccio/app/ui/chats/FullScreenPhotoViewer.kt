package com.piccio.app.ui.chats

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import kotlin.math.abs

/**
 * WhatsApp-style full-screen photo viewer:
 * - Edge-to-edge OLED black canvas
 * - Pinch-to-zoom (1x..5x) + smooth bounded pan
 * - Double-tap to toggle 1x / 2.5x zoom around tap point
 * - Single-tap to hide/show top & bottom overlays
 * - Swipe down at 1x zoom to dismiss
 * - Save directly to Gallery (Pictures/Piccio) on Android 9+ & Android 10+ Scoped Storage
 * - Native Share via FileProvider
 */
@Composable
fun FullScreenPhotoViewer(
    imageFile: File? = null,
    imageUrl: String? = null,
    title: String,
    subtitle: String? = null,
    caption: String? = null,
    mimeType: String = "image/jpeg",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 130.dp.toPx() } }

    var showControls by remember { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    var isSaving by remember { mutableStateOf(false) }
    var savedSuccess by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(feedbackBanner) {
        if (feedbackBanner != null) {
            delay(2_200L)
            feedbackBanner = null
        }
    }

    fun clampOffset(candidate: Offset, currentScale: Float): Offset {
        if (currentScale <= 1f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val maxX = (containerSize.width * (currentScale - 1f)) / 2f
        val maxY = (containerSize.height * (currentScale - 1f)) / 2f
        return Offset(
            x = candidate.x.coerceIn(-maxX, maxX),
            y = candidate.y.coerceIn(-maxY, maxY),
        )
    }

    fun performSaveToGallery() {
        if (isSaving) return
        scope.launch {
            isSaving = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = when {
                        imageFile != null && imageFile.exists() -> imageFile.readBytes()
                        !imageUrl.isNullOrBlank() -> URL(imageUrl).openStream().use { it.readBytes() }
                        else -> error("Image not available")
                    }
                    saveBytesToGallery(
                        context = context,
                        bytes = bytes,
                        mimeType = mimeType,
                        suggestedName = imageFile?.nameWithoutExtension ?: "Piccio_${System.currentTimeMillis()}",
                    )
                }
            }
            isSaving = false
            result.onSuccess {
                savedSuccess = true
                feedbackBanner = "Saved to Gallery"
            }.onFailure { err ->
                feedbackBanner = "Could not save: ${err.message ?: "error"}"
            }
        }
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            performSaveToGallery()
        } else {
            feedbackBanner = "Storage permission required to save photo"
        }
    }

    fun requestSave() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            performSaveToGallery()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) performSaveToGallery()
            else writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun sharePhoto() {
        scope.launch {
            runCatching {
                val shareFile = withContext(Dispatchers.IO) {
                    val ext = extensionForMime(mimeType)
                    val out = File(context.cacheDir, "share_${System.currentTimeMillis()}.$ext")
                    when {
                        imageFile != null && imageFile.exists() -> imageFile.copyTo(out, overwrite = true)
                        !imageUrl.isNullOrBlank() -> {
                            val bytes = URL(imageUrl).openStream().use { it.readBytes() }
                            out.writeBytes(bytes)
                        }
                        else -> error("Image unavailable")
                    }
                    out
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    shareFile,
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType.ifBlank { "image/*" }
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share photo"))
            }.onFailure { err ->
                feedbackBanner = "Share failed: ${err.message ?: "error"}"
            }
        }
    }

    val bgAlpha = (1f - (abs(dismissDragY) / (dismissThresholdPx * 2.4f))).coerceIn(0.32f, 1f)
    val model: Any? = imageFile ?: imageUrl

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = bgAlpha))
                .onSizeChanged { containerSize = it },
        ) {
            // Interactive Zoom / Pan / Double-Tap / Swipe-to-Dismiss Image Surface
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { showControls = !showControls },
                            onDoubleTap = { tapOffset ->
                                if (scale > 1.25f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    val targetScale = 2.6f
                                    val cx = containerSize.width / 2f
                                    val cy = containerSize.height / 2f
                                    val targetOffset = Offset(
                                        x = (cx - tapOffset.x) * (targetScale - 1f),
                                        y = (cy - tapOffset.y) * (targetScale - 1f),
                                    )
                                    scale = targetScale
                                    offset = clampOffset(targetOffset, targetScale)
                                }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var dragStarted = false
                            var accumulatedDrag = Offset.Zero
                            var isVerticalDismiss = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) {
                                    if (isVerticalDismiss) {
                                        if (abs(dismissDragY) >= dismissThresholdPx) {
                                            onDismiss()
                                        } else {
                                            dismissDragY = 0f
                                        }
                                    }
                                    break
                                }

                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()

                                if (pressedCount >= 2 || abs(zoomChange - 1f) > 0.005f) {
                                    // Pinch-to-zoom & two-finger pan
                                    dismissDragY = 0f
                                    isVerticalDismiss = false
                                    val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                                    val newOffset = if (newScale <= 1.01f) {
                                        Offset.Zero
                                    } else {
                                        clampOffset(offset + panChange, newScale)
                                    }
                                    scale = newScale
                                    offset = newOffset
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                } else {
                                    // Single-finger drag
                                    accumulatedDrag += panChange
                                    if (!dragStarted && accumulatedDrag.getDistance() > touchSlop) {
                                        dragStarted = true
                                        if (scale <= 1.02f && abs(accumulatedDrag.y) > abs(accumulatedDrag.x)) {
                                            isVerticalDismiss = true
                                        }
                                    }
                                    if (dragStarted) {
                                        if (scale > 1.02f) {
                                            offset = clampOffset(offset + panChange, scale)
                                            event.changes.forEach { if (it.pressed) it.consume() }
                                        } else if (isVerticalDismiss) {
                                            dismissDragY += panChange.y
                                            event.changes.forEach { if (it.pressed) it.consume() }
                                        }
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = model,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y + dismissDragY
                        },
                )
            }

            // Top WhatsApp Gradient Header (Back + Sender/Time + Save + Share)
            AnimatedVisibility(
                visible = showControls && abs(dismissDragY) < 24f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xD6000000), Color(0x88000000), Color.Transparent),
                            ),
                        )
                        .statusBarsPadding()
                        .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 22.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                color = Color.White,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    color = Color(0xFFB5B5BC),
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            onClick = { requestSave() },
                            enabled = !isSaving,
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = if (savedSuccess) Icons.Rounded.Check else Icons.Rounded.Download,
                                    contentDescription = "Save to Gallery",
                                    tint = if (savedSuccess) PiccioColors.IosBlue else Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                        IconButton(onClick = { sharePhoto() }) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share Photo",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            // Floating Confirmation Pill ("Saved to Gallery")
            AnimatedVisibility(
                visible = feedbackBanner != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 86.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE81C1C1E))
                        .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (savedSuccess) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = PiccioColors.IosBlue,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = feedbackBanner.orEmpty(),
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            // Bottom WhatsApp Gradient Bar (Caption + Quick Actions + Zoom Reset Pill)
            AnimatedVisibility(
                visible = showControls && abs(dismissDragY) < 24f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0x99000000), Color(0xDF000000)),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!caption.isNullOrBlank()) {
                        Text(
                            text = caption,
                            color = Color.White,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Share button
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable { sharePhoto() }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Share",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        // Zoom indicator & 1-tap reset pill when zoomed
                        if (scale > 1.05f) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        scale = 1f
                                        offset = Offset.Zero
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomOutMap,
                                    contentDescription = "Reset zoom",
                                    tint = PiccioColors.IosBlue,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "${String.format(java.util.Locale.US, "%.1f", scale)}x",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        // Save to Gallery button
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (savedSuccess) PiccioColors.IosBlue.copy(alpha = 0.28f)
                                    else PiccioColors.IosBlue,
                                )
                                .clickable(enabled = !isSaving) { requestSave() }
                                .padding(horizontal = 15.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (savedSuccess) Icons.Rounded.Check else Icons.Rounded.Download,
                                contentDescription = "Save",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (savedSuccess) "Saved" else "Save",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun extensionForMime(mimeType: String): String {
    return when {
        mimeType.contains("png", ignoreCase = true) -> "png"
        mimeType.contains("webp", ignoreCase = true) -> "webp"
        mimeType.contains("gif", ignoreCase = true) -> "gif"
        else -> "jpg"
    }
}

private fun saveBytesToGallery(
    context: Context,
    bytes: ByteArray,
    mimeType: String,
    suggestedName: String,
) {
    val cleanMime = if (mimeType.startsWith("image/")) mimeType else "image/jpeg"
    val ext = extensionForMime(cleanMime)
    val safeBase = suggestedName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "Piccio" }
    val displayName = "${safeBase}_${System.currentTimeMillis()}.$ext"

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, cleanMime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Piccio")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore insert failed")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("Could not open gallery stream")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    } else {
        @Suppress("DEPRECATION")
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val piccioDir = File(picturesDir, "Piccio").apply { if (!exists()) mkdirs() }
        val outFile = File(piccioDir, displayName)
        FileOutputStream(outFile).use { it.write(bytes) }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(outFile.absolutePath),
            arrayOf(cleanMime),
            null,
        )
    }
}
