package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.ui.theme.IndigoAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

/**
 * Professional Story Creation Studio:
 * - Camera / Gallery photo capture
 * - Real-time ColorMatrix filter carousel & live preview
 * - Zero-permission device song picker (OpenDocument audio MIME) with live preview playback & start-time trim
 * - 24-hour ephemeral TTL & Firebase Firestore sync
 */
@Composable
fun CreateStoryDialog(
    defaultIsBusiness: Boolean = true,
    onDismiss: () -> Unit,
    onPostStory: (
        caption: String,
        mediaUrl: String,
        isBusiness: Boolean,
        ttlHours: Int,
        filterId: String,
        musicTitle: String,
        musicArtist: String,
        musicUri: String,
        musicStartMs: Long,
        showMusicSticker: Boolean,
        showMusicLyrics: Boolean,
        musicLyrics: String,
        musicPosX: Float,
        musicPosY: Float,
        fontStyleId: String
    ) -> Unit,
    onPostStoryWithResult: ((
        caption: String,
        mediaUrl: String,
        isBusiness: Boolean,
        ttlHours: Int,
        filterId: String,
        musicTitle: String,
        musicArtist: String,
        musicUri: String,
        musicStartMs: Long,
        showMusicSticker: Boolean,
        showMusicLyrics: Boolean,
        musicLyrics: String,
        musicPosX: Float,
        musicPosY: Float,
        fontStyleId: String,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var caption by remember { mutableStateOf("") }
    var isBusiness by remember(defaultIsBusiness) { mutableStateOf(defaultIsBusiness) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var capturedMediaUri by remember { mutableStateOf<String?>(null) }
    var selectedFilter by remember { mutableStateOf(StoryFilter.NONE) }
    var selectedFontStyle by remember { mutableStateOf(StoryFontStyle.CLASSIC) }

    // Instagram-style Photo & Text Studio Edits ("تعديلات")
    var showPhotoEditsPanel by remember { mutableStateOf(true) }
    var editBrightness by remember { mutableFloatStateOf(0f) }
    var editContrast by remember { mutableFloatStateOf(1f) }
    var editSaturation by remember { mutableFloatStateOf(1f) }
    var editZoomScale by remember { mutableFloatStateOf(1f) }
    var editFlipHorizontal by remember { mutableStateOf(false) }

    var selectedBgPreset by remember { mutableStateOf(StoryBackgroundPreset.INSTAGRAM_SUNSET) }
    var selectedTextColor by remember { mutableStateOf(Color.White) }
    var textSizeSp by remember { mutableFloatStateOf(18f) }
    var textAlignMode by remember { mutableStateOf(TextAlign.Center) }
    var hasTextBackdrop by remember { mutableStateOf(true) }
    var textPosX by remember { mutableFloatStateOf(0.5f) }
    var textPosY by remember { mutableFloatStateOf(0.82f) }
    var textOverlaySize by remember { mutableStateOf(IntSize.Zero) }
    var selectedStickerBadge by remember { mutableStateOf<String?>(null) }

    // Device song studio state
    var selectedAudio by remember { mutableStateOf<StoryAudioTrack?>(null) }
    var songTitleInput by remember { mutableStateOf("") }
    var songArtistInput by remember { mutableStateOf("") }
    var musicStartMs by remember { mutableLongStateOf(0L) }
    var showMusicSticker by remember { mutableStateOf(true) }
    var showMusicLyrics by remember { mutableStateOf(false) }
    var musicLyricsInput by remember { mutableStateOf("") }
    var musicPosX by remember { mutableFloatStateOf(0.5f) }
    var musicPosY by remember { mutableFloatStateOf(0.60f) }
    var previewCanvasSize by remember { mutableStateOf(IntSize.Zero) }
    var stickerWidgetSize by remember { mutableStateOf(IntSize.Zero) }
    var isImportingAudio by remember { mutableStateOf(false) }
    var isAudioPreviewPlaying by remember { mutableStateOf(false) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var showMusicSelectionSheet by remember { mutableStateOf(false) }
    var isPosting by remember { mutableStateOf(false) }

    fun stopAudioPreview() {
        try {
            previewPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            previewPlayer?.release()
        } catch (_: Exception) {
        }
        previewPlayer = null
        isAudioPreviewPlaying = false
    }

    fun toggleAudioPreview() {
        val track = selectedAudio ?: return
        if (isAudioPreviewPlaying) {
            stopAudioPreview()
        } else {
            stopAudioPreview()
            isAudioPreviewPlaying = true
            previewPlayer = StoryMediaHelper.startStoryAudioPlayer(
                context = context,
                uriOrPath = track.uri,
                startMs = musicStartMs
            )
            if (previewPlayer == null) {
                isAudioPreviewPlaying = false
                Toast.makeText(context, "تعذر تشغيل المقطع الصوتي للمعاينة", Toast.LENGTH_SHORT).show()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopAudioPreview()
        }
    }

    val instaGradient = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF))
        )
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            capturedBitmap = bitmap
            capturedMediaUri = StoryMediaHelper.saveBitmapToLocalCache(context, bitmap)
            Toast.makeText(context, "تم التقاط الصورة بنجاح", Toast.LENGTH_SHORT).show()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            capturedMediaUri = uri.toString()
            capturedBitmap = null
            Toast.makeText(context, "تم اختيار الصورة من المعرض", Toast.LENGTH_SHORT).show()
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isImportingAudio = true
            stopAudioPreview()
            scope.launch {
                val track = withContext(Dispatchers.IO) {
                    StoryMediaHelper.copyPickedAudioToAppStorage(context, uri)
                }
                isImportingAudio = false
                if (track != null) {
                    selectedAudio = track
                    songTitleInput = track.title
                    songArtistInput = track.artist
                    musicStartMs = 0L
                    musicLyricsInput = StoryMediaHelper.defaultLyricsForTrack(track.title, track.artist)
                    Toast.makeText(context, "تم إضافة الأغنية: ${track.title}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "تعذر استيراد الملف الصوتي، جرب ملفاً آخر", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            cameraLauncher.launch(null)
        } else {
            Toast.makeText(context, "إذن الكاميرا مطلوب لالتقاط صور للستوري", Toast.LENGTH_LONG).show()
        }
    }

    fun launchCamera() {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) cameraLauncher.launch(null)
        else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val expirationTimestamp = remember { System.currentTimeMillis() + 24 * 3600 * 1000L }
    val formattedExpiration = remember(expirationTimestamp) {
        SimpleDateFormat("h:mm a - EEEE", Locale("ar")).format(Date(expirationTimestamp))
    }

    Dialog(
        onDismissRequest = {
            if (!isPosting) {
                stopAudioPreview()
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.93f)
                .padding(vertical = 12.dp)
                .testTag("create_story_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ستوديو القصة الاحترافي",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "فلاتر بصرية • مكتبة موسيقى وكلمات • LAIT PRO",
                            fontSize = 11.sp,
                            color = IndigoAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(
                        onClick = {
                            stopAudioPreview()
                            onDismiss()
                        },
                        enabled = !isPosting,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_story_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إغلاق",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }

                // Live Instagram-Style 9:16 Story Canvas Preview with Filter, Photo Adjustments, Font Style & Draggable Widgets
                val isDarkPreviewTheme = com.example.ui.theme.LocalIsDarkTheme.current
                val hasMedia = capturedBitmap != null || capturedMediaUri != null
                val previewCanvasColors = when {
                    hasMedia -> listOf(Color(0xFF09090B), Color(0xFF000000))
                    selectedBgPreset == StoryBackgroundPreset.CLASSIC_THEME && !isDarkPreviewTheme ->
                        listOf(Color(0xFFFFFFFF), Color(0xFFF4F4F5))
                    else -> selectedBgPreset.colors
                }
                val previewTextColor = when {
                    hasMedia -> selectedTextColor
                    selectedBgPreset == StoryBackgroundPreset.CLASSIC_THEME && !isDarkPreviewTheme -> Color(0xFF0F172A)
                    else -> selectedTextColor
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(335.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.verticalGradient(previewCanvasColors))
                        .border(1.5.dp, selectedFilter.accentColor.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                        .onSizeChanged { previewCanvasSize = it }
                ) {
                    val activeColorFilter = remember(selectedFilter, editBrightness, editContrast, editSaturation) {
                        selectedFilter.toComposeColorFilterWithEdits(
                            brightness = editBrightness,
                            contrast = editContrast,
                            saturation = editSaturation
                        )
                    }
                    val activeOverlay = remember(selectedFilter) { selectedFilter.overlayBrush() }
                    val photoTransformModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = (if (editFlipHorizontal) -1f else 1f) * editZoomScale
                            scaleY = editZoomScale
                        }

                    if (capturedBitmap != null) {
                        Image(
                            bitmap = capturedBitmap!!.asImageBitmap(),
                            contentDescription = "معاينة الصورة",
                            contentScale = ContentScale.Crop,
                            colorFilter = activeColorFilter,
                            modifier = photoTransformModifier
                        )
                    } else if (capturedMediaUri != null) {
                        AsyncImage(
                            model = capturedMediaUri,
                            contentDescription = "معاينة الصورة المختارة",
                            contentScale = ContentScale.Crop,
                            colorFilter = activeColorFilter,
                            modifier = photoTransformModifier
                        )
                    } else {
                        // Artistic Instagram Story Preview Mode
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(instaGradient)
                                    .clickable { launchCamera() }
                                    .testTag("launch_camera_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = "التقاط صورة",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = caption.ifBlank { "التقط صورة أو اختر من المعرض لتطبيق الفلتر والتعديلات" },
                                style = selectedFontStyle.toTextStyle(
                                    accentColor = selectedFilter.accentColor,
                                    fontSize = textSizeSp.sp,
                                    textColor = if (selectedFontStyle.hasSolidPill) Color(0xFF09090B) else previewTextColor,
                                    textAlign = textAlignMode
                                ),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .then(
                                        if (selectedFontStyle.hasSolidPill) {
                                            Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White.copy(alpha = 0.92f))
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        } else if (hasTextBackdrop && caption.isNotBlank()) {
                                            Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.Black.copy(alpha = 0.45f))
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { launchCamera() },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("الكاميرا", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("المعرض", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (activeOverlay != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(activeOverlay)
                        )
                    }

                    // Top Preview Overlay Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Black.copy(alpha = 0.62f),
                            border = BorderStroke(1.dp, selectedFilter.accentColor.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = selectedFilter.accentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "فلتر: ${selectedFilter.labelAr}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (capturedBitmap != null || capturedMediaUri != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = { launchCamera() },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f))
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = "تبديل بالكاميرا", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = {
                                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f))
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = "تبديل من المعرض", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = {
                                        capturedBitmap = null
                                        capturedMediaUri = null
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xCCEF4444))
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف الصورة", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }

                    // Draggable Music / Lyrics Widget positioned anywhere on the canvas
                    if (selectedAudio != null && showMusicSticker) {
                        val stickerOffset = computeNormalizedChildOffset(
                            containerSize = previewCanvasSize,
                            childSize = stickerWidgetSize,
                            posX = musicPosX,
                            posY = musicPosY
                        )
                        Box(
                            modifier = Modifier
                                .offset { stickerOffset }
                                .onSizeChanged { stickerWidgetSize = it }
                                .widthIn(max = 260.dp)
                                .pointerInput(previewCanvasSize) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        if (previewCanvasSize.width > 0 && previewCanvasSize.height > 0) {
                                            musicPosX = (musicPosX + dragAmount.x / previewCanvasSize.width.toFloat())
                                                .coerceIn(0.14f, 0.86f)
                                            musicPosY = (musicPosY + dragAmount.y / previewCanvasSize.height.toFloat())
                                                .coerceIn(0.16f, 0.88f)
                                        }
                                    }
                                }
                                .testTag("draggable_music_sticker")
                        ) {
                            StoryMusicOverlayWidget(
                                title = songTitleInput.ifBlank { selectedAudio!!.title },
                                artist = songArtistInput.ifBlank { selectedAudio!!.artist },
                                showLyrics = showMusicLyrics,
                                lyricsText = musicLyricsInput,
                                fontStyle = selectedFontStyle,
                                accentColor = selectedFilter.accentColor,
                                isPlaying = isAudioPreviewPlaying,
                                modifier = Modifier.testTag("preview_music_sticker")
                            )
                        }
                    } else if (selectedAudio != null && !showMusicSticker) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.58f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .testTag("hidden_music_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(13.dp))
                                Text("صوت بالخلفية (البطاقة مخفية)", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Optional Sticker Stamp Badge on Canvas
                    selectedStickerBadge?.let { badge ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.92f),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 52.dp)
                                .clickable { selectedStickerBadge = null }
                                .testTag("story_canvas_sticker_badge")
                        ) {
                            Text(
                                text = badge,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF0F172A),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Draggable Caption Text Overlay on Photo
                    if (hasMedia && caption.isNotBlank()) {
                        val textOffset = computeNormalizedChildOffset(
                            containerSize = previewCanvasSize,
                            childSize = textOverlaySize,
                            posX = textPosX,
                            posY = textPosY
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                selectedFontStyle.hasSolidPill -> Color.White.copy(alpha = 0.92f)
                                hasTextBackdrop -> Color.Black.copy(alpha = 0.62f)
                                else -> Color.Transparent
                            },
                            border = if (selectedFontStyle.hasSolidPill || hasTextBackdrop) {
                                BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            } else null,
                            modifier = Modifier
                                .offset { textOffset }
                                .onSizeChanged { textOverlaySize = it }
                                .widthIn(max = 280.dp)
                                .pointerInput(previewCanvasSize) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        if (previewCanvasSize.width > 0 && previewCanvasSize.height > 0) {
                                            textPosX = (textPosX + dragAmount.x / previewCanvasSize.width.toFloat())
                                                .coerceIn(0.15f, 0.85f)
                                            textPosY = (textPosY + dragAmount.y / previewCanvasSize.height.toFloat())
                                                .coerceIn(0.18f, 0.90f)
                                        }
                                    }
                                }
                        ) {
                            Text(
                                text = caption,
                                style = selectedFontStyle.toTextStyle(
                                    accentColor = selectedFilter.accentColor,
                                    fontSize = textSizeSp.sp,
                                    textColor = if (selectedFontStyle.hasSolidPill) Color(0xFF0F172A) else selectedTextColor,
                                    textAlign = textAlignMode
                                ),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Instagram-Style Font Picker Strip
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.TextFields, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "نوع الخط",
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${selectedFontStyle.labelAr} • ${selectedFontStyle.labelEn}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_font_styles_carousel")
                    ) {
                        items(StoryFontStyle.entries, key = { it.id }) { fontOption ->
                            val isSelected = selectedFontStyle == fontOption
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .clickable { selectedFontStyle = fontOption }
                                    .testTag("story_font_${fontOption.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Aa أب",
                                        style = fontOption.toTextStyle(
                                            accentColor = if (isSelected) Color.White else IndigoAccent,
                                            fontSize = 14.sp,
                                            textColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                    Text(
                                        text = fontOption.labelAr,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                    )
                                }
                            }
                        }
                    }

                    // Text Style Customization Strip (Color Swatches, Alignment, Size, Stickers, Backgrounds)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_text_edits_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Color Swatches
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("story_text_color_picker"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "لون النص:",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(
                                        Color.White,
                                        Color(0xFF0F172A),
                                        Color(0xFFF59E0B),
                                        Color(0xFFF43F5E),
                                        Color(0xFF38BDF8),
                                        Color(0xFF10B981),
                                        Color(0xFFC084FC)
                                    ).forEach { swatch ->
                                        val isChosen = selectedTextColor == swatch
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(swatch)
                                                .border(
                                                    width = if (isChosen) 2.5.dp else 1.dp,
                                                    color = if (isChosen) IndigoAccent else Color.Gray.copy(alpha = 0.5f),
                                                    shape = CircleShape
                                                )
                                                .clickable { selectedTextColor = swatch }
                                        )
                                    }
                                }
                            }

                            // Alignment, Backdrop & Font Size Quick Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = hasTextBackdrop,
                                    onClick = { hasTextBackdrop = !hasTextBackdrop },
                                    label = { Text("خلفية", fontSize = 11.sp) },
                                    leadingIcon = { Icon(Icons.Default.FormatColorFill, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    modifier = Modifier.testTag("story_text_backdrop_chip")
                                )
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        textAlignMode = when (textAlignMode) {
                                            TextAlign.Center -> TextAlign.Start
                                            TextAlign.Start -> TextAlign.End
                                            else -> TextAlign.Center
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = when (textAlignMode) {
                                                TextAlign.Start -> "يمين"
                                                TextAlign.End -> "يسار"
                                                else -> "وسط"
                                            },
                                            fontSize = 11.sp
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Default.FormatAlignCenter, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    modifier = Modifier.testTag("story_text_align_chip")
                                )
                                Text(
                                    text = "${textSizeSp.toInt()}pt",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoAccent
                                )
                                Slider(
                                    value = textSizeSp,
                                    onValueChange = { textSizeSp = it },
                                    valueRange = 13f..26f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(24.dp)
                                        .testTag("story_text_size_slider")
                                )
                            }

                            // Quick Sticker Stamps
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("story_stickers_row")
                            ) {
                                val stickers = listOf("🔥 حصري", "✨ يومياتي", "🇩🇿 الجزائر", "🎵 مزاج", "💯 طاقة", "👑 VIP")
                                items(stickers) { sticker ->
                                    val isChosen = selectedStickerBadge == sticker
                                    FilterChip(
                                        selected = isChosen,
                                        onClick = {
                                            selectedStickerBadge = if (isChosen) null else sticker
                                        },
                                        label = { Text(sticker, fontSize = 11.sp) }
                                    )
                                }
                            }

                            // Background Gradient Presets (when creating text story)
                            if (capturedBitmap == null && capturedMediaUri == null) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("story_bg_presets_row")
                                ) {
                                    items(StoryBackgroundPreset.entries, key = { it.id }) { preset ->
                                        val isSelected = selectedBgPreset == preset
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(
                                                if (isSelected) 2.dp else 1.dp,
                                                if (isSelected) IndigoAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                            ),
                                            modifier = Modifier
                                                .clickable { selectedBgPreset = preset }
                                                .testTag("story_bg_preset_${preset.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .background(Brush.linearGradient(preset.colors))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = preset.labelAr,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = preset.contentColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Professional Filter Strip
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "اختر الفلتر الاحترافي",
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = selectedFilter.labelAr,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = selectedFilter.accentColor
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_filters_carousel")
                    ) {
                        items(StoryFilter.entries, key = { it.id }) { filter ->
                            val isSelected = selectedFilter == filter
                            val thumbFilter = remember(filter) { filter.toComposeColorFilter() }
                            val thumbOverlay = remember(filter) { filter.overlayBrush() }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(72.dp)
                                    .clickable { selectedFilter = filter }
                                    .testTag("story_filter_${filter.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(66.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) filter.accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF312E81), filter.accentColor.copy(alpha = 0.8f))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (capturedBitmap != null) {
                                        Image(
                                            bitmap = capturedBitmap!!.asImageBitmap(),
                                            contentDescription = filter.labelAr,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = thumbFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else if (capturedMediaUri != null) {
                                        AsyncImage(
                                            model = capturedMediaUri,
                                            contentDescription = filter.labelAr,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = thumbFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = filter.labelAr,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    if (thumbOverlay != null) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(thumbOverlay)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = filter.labelAr,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                                    color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Photo Studio Adjustments Panel ("تعديلات الصورة")
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_photo_adjustments_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.clickable { showPhotoEditsPanel = !showPhotoEditsPanel }
                                ) {
                                    Icon(Icons.Default.PhotoFilter, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "تعديلات الصورة (إضاءة • تباين • تدوير)",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalIconButton(
                                        onClick = { editFlipHorizontal = !editFlipHorizontal },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("story_flip_horizontal_button")
                                    ) {
                                        Icon(Icons.Default.Flip, contentDescription = "عكس الصورة", modifier = Modifier.size(16.dp))
                                    }
                                    FilledTonalIconButton(
                                        onClick = {
                                            editBrightness = 0.06f
                                            editContrast = 1.12f
                                            editSaturation = 1.18f
                                        },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("story_auto_enhance_button")
                                    ) {
                                        Icon(Icons.Default.AutoFixHigh, contentDescription = "تحسين تلقائي", modifier = Modifier.size(16.dp))
                                    }
                                    FilledTonalIconButton(
                                        onClick = {
                                            editBrightness = 0f
                                            editContrast = 1f
                                            editSaturation = 1f
                                            editZoomScale = 1f
                                            editFlipHorizontal = false
                                        },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("story_reset_edits_button")
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "إعادة ضبط التعديلات", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            AnimatedVisibility(visible = showPhotoEditsPanel) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StoryEditSliderRow(
                                        label = "السطوع",
                                        value = editBrightness,
                                        valueRange = -0.25f..0.25f,
                                        valueText = "${(editBrightness * 100).toInt()}%",
                                        onValueChange = { editBrightness = it },
                                        tag = "story_brightness_slider"
                                    )
                                    StoryEditSliderRow(
                                        label = "التباين",
                                        value = editContrast,
                                        valueRange = 0.65f..1.45f,
                                        valueText = "${(editContrast * 100).toInt()}%",
                                        onValueChange = { editContrast = it },
                                        tag = "story_contrast_slider"
                                    )
                                    StoryEditSliderRow(
                                        label = "التشبع",
                                        value = editSaturation,
                                        valueRange = 0f..1.8f,
                                        valueText = "${(editSaturation * 100).toInt()}%",
                                        onValueChange = { editSaturation = it },
                                        tag = "story_saturation_slider"
                                    )
                                    StoryEditSliderRow(
                                        label = "التكبير",
                                        value = editZoomScale,
                                        valueRange = 1f..1.8f,
                                        valueText = String.format(Locale.US, "%.1fx", editZoomScale),
                                        onValueChange = { editZoomScale = it },
                                        tag = "story_zoom_slider"
                                    )
                                }
                            }
                        }
                    }
                }

                // Device Audio / Song Studio
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (selectedAudio != null) IndigoAccent.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = IndigoAccent.copy(alpha = 0.16f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = IndigoAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "إرفاق موسيقى للستوري",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (selectedAudio == null) {
                                        "اختر من مكتبة الموسيقى أونلاين أو من ملفات هاتفك"
                                    } else {
                                        "المقطع المختار (${StoryMediaHelper.formatAudioTime(selectedAudio!!.durationMs)})"
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    stopAudioPreview()
                                    showMusicSelectionSheet = true
                                },
                                enabled = !isImportingAudio && !isPosting,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("open_music_api_picker_button")
                            ) {
                                Icon(Icons.Default.LibraryMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "مكتبة الموسيقى",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                enabled = !isImportingAudio && !isPosting,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("pick_story_audio_button")
                            ) {
                                if (isImportingAudio) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "من جهازك",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = selectedAudio != null) {
                            val track = selectedAudio
                            if (track != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = { toggleAudioPreview() },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("preview_story_audio_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isAudioPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = if (isAudioPreviewPlaying) "إيقاف المعاينة" else "معاينة الأغنية"
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isAudioPreviewPlaying) "إيقاف المعاينة" else "استماع للمقطع",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                stopAudioPreview()
                                                selectedAudio = null
                                                songTitleInput = ""
                                                songArtistInput = ""
                                                musicStartMs = 0L
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("remove_story_audio_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "إزالة الأغنية",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("إزالة", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = songTitleInput,
                                            onValueChange = { songTitleInput = it },
                                            label = { Text("عنوان الأغنية", fontSize = 11.5.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = songArtistInput,
                                            onValueChange = { songArtistInput = it },
                                            label = { Text("الفنان / المؤدي", fontSize = 11.5.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    val maxStartMs = (track.durationMs - 5_000L).coerceAtLeast(1_000L)
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "بداية تشغيل المقطع في القصة",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                            )
                                            Text(
                                                text = StoryMediaHelper.formatAudioTime(musicStartMs),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Black,
                                                color = IndigoAccent
                                            )
                                        }
                                        Slider(
                                            value = musicStartMs.toFloat().coerceIn(0f, maxStartMs.toFloat()),
                                            onValueChange = { newVal ->
                                                musicStartMs = newVal.toLong()
                                            },
                                            onValueChangeFinished = {
                                                if (isAudioPreviewPlaying) {
                                                    try {
                                                        previewPlayer?.seekTo(musicStartMs.toInt())
                                                    } catch (_: Exception) {
                                                    }
                                                }
                                            },
                                            valueRange = 0f..maxStartMs.toFloat(),
                                            modifier = Modifier.testTag("story_audio_start_slider")
                                        )
                                    }

                                    // Music Visibility, Lyrics Toggle & Canvas Position Controls (Instagram Style)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            // 1. Show or Hide Music Card on Story
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "إظهار الأغنية على القصة",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = if (showMusicSticker) {
                                                            "البطاقة ظاهرة على القصة ويمكن سحبها لأي مكان"
                                                        } else {
                                                            "مخفية: الأغنية تشتغل في الخلفية بدون بطاقة"
                                                        },
                                                        fontSize = 10.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                                    )
                                                }
                                                Switch(
                                                    checked = showMusicSticker,
                                                    onCheckedChange = { showMusicSticker = it },
                                                    modifier = Modifier.testTag("toggle_music_visibility_switch")
                                                )
                                            }

                                            // 2. With Lyrics vs Card Without Lyrics
                                            AnimatedVisibility(visible = showMusicSticker) {
                                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = "عرض بالكلمات (Lyrics)",
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 12.5.sp,
                                                                color = MaterialTheme.colorScheme.onSurface
                                                            )
                                                            Text(
                                                                text = if (showMusicLyrics) {
                                                                    "تظهر كلمات الأغنية بالخط المختار"
                                                                } else {
                                                                    "بطاقة الأغنية فقط بدون كلمات"
                                                                },
                                                                fontSize = 10.5.sp,
                                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                                            )
                                                        }
                                                        Switch(
                                                            checked = showMusicLyrics,
                                                            onCheckedChange = { enabled ->
                                                                showMusicLyrics = enabled
                                                                if (enabled && musicLyricsInput.isBlank()) {
                                                                    musicLyricsInput = StoryMediaHelper.defaultLyricsForTrack(
                                                                        songTitleInput.ifBlank { track.title },
                                                                        songArtistInput.ifBlank { track.artist }
                                                                    )
                                                                }
                                                            },
                                                            modifier = Modifier.testTag("toggle_music_lyrics_switch")
                                                        )
                                                    }

                                                    AnimatedVisibility(visible = showMusicLyrics) {
                                                        OutlinedTextField(
                                                            value = musicLyricsInput,
                                                            onValueChange = { musicLyricsInput = it },
                                                            label = { Text("كلمات الأغنية على القصة", fontSize = 11.5.sp) },
                                                            placeholder = { Text("اكتب أو عدّل كلمات المقطع...") },
                                                            minLines = 2,
                                                            maxLines = 4,
                                                            shape = RoundedCornerShape(12.dp),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .testTag("story_music_lyrics_input")
                                                        )
                                                    }

                                                    // 3. Quick Placement Presets + Drag Hint
                                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text(
                                                            text = "مكان الأغنية على القصة (اسحبها في المعاينة أو اختر موضعاً)",
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                                        )
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            listOf(
                                                                Triple("أعلى", 0.5f, 0.24f),
                                                                Triple("وسط", 0.5f, 0.50f),
                                                                Triple("أسفل", 0.5f, 0.78f),
                                                                Triple("يسار", 0.28f, 0.50f),
                                                                Triple("يمين", 0.72f, 0.50f)
                                                            ).forEach { (label, px, py) ->
                                                                val isNear = kotlin.math.abs(musicPosX - px) < 0.08f && kotlin.math.abs(musicPosY - py) < 0.08f
                                                                FilterChip(
                                                                    selected = isNear,
                                                                    onClick = {
                                                                        musicPosX = px
                                                                        musicPosY = py
                                                                    },
                                                                    label = { Text(label, fontSize = 10.5.sp) },
                                                                    modifier = Modifier.testTag("music_pos_preset_$label")
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Caption Input
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("اكتب تعليقاً على القصة...") },
                    placeholder = { Text("شارك لحظتك، إنجازك، أو حالتك اليوم...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp)
                        .testTag("story_caption_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                // Publish Button
                Button(
                    onClick = {
                        stopAudioPreview()
                        val combinedCaption = buildString {
                            if (caption.isNotBlank()) append(caption.trim())
                            selectedStickerBadge?.let { badge ->
                                if (isNotEmpty()) append(" • ")
                                append(badge)
                            }
                        }.ifBlank { "قصة جديدة" }
                        isPosting = true
                        scope.launch {
                            val finalMediaUrl = if (capturedBitmap != null || !capturedMediaUri.isNullOrBlank()) {
                                withContext(Dispatchers.IO) {
                                    StoryMediaHelper.bakeStoryPhotoWithEdits(
                                        context = context,
                                        bitmap = capturedBitmap,
                                        mediaUri = capturedMediaUri,
                                        filter = selectedFilter,
                                        brightness = editBrightness,
                                        contrast = editContrast,
                                        saturation = editSaturation,
                                        flipHorizontal = editFlipHorizontal,
                                        zoomScale = editZoomScale
                                    )
                                }
                            } else {
                                ""
                            }
                            val resolvedTitle = songTitleInput.trim().ifBlank { selectedAudio?.title.orEmpty() }
                            val resolvedArtist = songArtistInput.trim().ifBlank { selectedAudio?.artist.orEmpty() }
                            val resolvedMusicUri = selectedAudio?.uri.orEmpty()
                            val resolvedLyrics = musicLyricsInput.trim()

                            if (onPostStoryWithResult != null) {
                                onPostStoryWithResult(
                                    combinedCaption,
                                    finalMediaUrl,
                                    isBusiness,
                                    24,
                                    selectedFilter.id,
                                    resolvedTitle,
                                    resolvedArtist,
                                    resolvedMusicUri,
                                    musicStartMs,
                                    showMusicSticker,
                                    showMusicLyrics,
                                    resolvedLyrics,
                                    musicPosX,
                                    musicPosY,
                                    selectedFontStyle.id
                                ) { result ->
                                    isPosting = false
                                    result.fold(
                                        onSuccess = {
                                            Toast.makeText(
                                                context,
                                                "تم نشر القصة بنجاح مع المؤثرات والتعديلات",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            onDismiss()
                                        },
                                        onFailure = { err ->
                                            Toast.makeText(
                                                context,
                                                err.localizedMessage ?: "تعذر نشر القصة — تم حفظها لإعادة المحاولة",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    )
                                }
                            } else {
                                onPostStory(
                                    combinedCaption,
                                    finalMediaUrl,
                                    isBusiness,
                                    24,
                                    selectedFilter.id,
                                    resolvedTitle,
                                    resolvedArtist,
                                    resolvedMusicUri,
                                    musicStartMs,
                                    showMusicSticker,
                                    showMusicLyrics,
                                    resolvedLyrics,
                                    musicPosX,
                                    musicPosY,
                                    selectedFontStyle.id
                                )
                                isPosting = false
                                Toast.makeText(
                                    context,
                                    "تم نشر القصة بنجاح مع المؤثرات والتعديلات",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = (caption.isNotBlank() || capturedBitmap != null || !capturedMediaUri.isNullOrBlank() || selectedAudio != null || selectedStickerBadge != null) && !isPosting,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("publish_story_button")
                ) {
                    if (isPosting) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("جاري النشر...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("نشر القصة الاحترافية", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showMusicSelectionSheet) {
        MusicSelectionSheet(
            selectedTrackUri = selectedAudio?.uri.orEmpty(),
            onTrackSelected = { track ->
                stopAudioPreview()
                selectedAudio = StoryAudioTrack(
                    uri = track.previewUrl,
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs
                )
                songTitleInput = track.title
                songArtistInput = track.artist
                musicStartMs = 0L
                musicLyricsInput = StoryMediaHelper.defaultLyricsForTrack(track.title, track.artist)
                Toast.makeText(context, "تم إرفاق: ${track.title}", Toast.LENGTH_SHORT).show()
            },
            onPickLocalAudioClick = {
                audioPickerLauncher.launch(arrayOf("audio/*"))
            },
            onDismiss = { showMusicSelectionSheet = false }
        )
    }
}

@Composable
private fun StoryEditSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            modifier = Modifier.width(46.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
                .testTag(tag)
        )
        Text(
            text = valueText,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = IndigoAccent,
            modifier = Modifier.width(42.dp),
            textAlign = TextAlign.End
        )
    }
}
