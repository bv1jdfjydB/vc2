package com.example.ui.components

import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.remote.MusicCategory
import com.example.data.remote.MusicProviderRepository
import com.example.data.remote.MusicTrackItem
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed class MusicBrowserUiState {
    object Loading : MusicBrowserUiState()
    data class Success(val tracks: List<MusicTrackItem>) : MusicBrowserUiState()
    data class Error(val message: String) : MusicBrowserUiState()
}

/**
 * Online Music Selection Bottom Sheet backed by MusicProviderRepository (iTunes Search / Deezer Public API).
 * Lets users browse mood/genre categories, search real tracks, listen to live 30s previews,
 * and attach a track to their 24h story post.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicSelectionSheet(
    selectedTrackUri: String = "",
    onTrackSelected: (MusicTrackItem) -> Unit,
    onPickLocalAudioClick: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    repository: MusicProviderRepository = MusicProviderRepository.instance
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(MusicCategory.TRENDING) }
    var uiState by remember { mutableStateOf<MusicBrowserUiState>(MusicBrowserUiState.Loading) }
    var reloadTrigger by remember { mutableIntStateOf(0) }

    // Inline preview audio player state
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingTrackId by remember { mutableStateOf<String?>(null) }
    var preparingTrackId by remember { mutableStateOf<String?>(null) }

    fun stopPreviewPlayer() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        playingTrackId = null
        preparingTrackId = null
    }

    fun toggleTrackPreview(track: MusicTrackItem) {
        if (playingTrackId == track.id || preparingTrackId == track.id) {
            stopPreviewPlayer()
            return
        }
        stopPreviewPlayer()
        preparingTrackId = track.id
        val player = StoryMediaHelper.startStoryAudioPlayer(
            context = context,
            uriOrPath = track.previewUrl,
            startMs = 0L,
            onPrepared = {
                preparingTrackId = null
                playingTrackId = track.id
            }
        )
        if (player == null) {
            preparingTrackId = null
            Toast.makeText(context, "تعذر تشغيل المعاينة الصوتية لهذا المقطع", Toast.LENGTH_SHORT).show()
        } else {
            mediaPlayer = player
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopPreviewPlayer()
        }
    }

    // Fetch category or debounced search results from Music Provider API
    LaunchedEffect(searchQuery, selectedCategory, reloadTrigger) {
        val cleanQuery = searchQuery.trim()
        if (cleanQuery.isNotEmpty()) {
            delay(420L)
        }
        uiState = MusicBrowserUiState.Loading
        val result = if (cleanQuery.isNotEmpty()) {
            repository.searchTracks(cleanQuery)
        } else {
            repository.fetchCategoryTracks(selectedCategory)
        }
        uiState = result.fold(
            onSuccess = { tracks -> MusicBrowserUiState.Success(tracks) },
            onFailure = { error ->
                MusicBrowserUiState.Error(
                    error.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "تعذر الاتصال بمكتبة الموسيقى. تحقق من الإنترنت وحاول مجدداً."
                )
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = {
            stopPreviewPlayer()
            onDismiss()
        },
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("music_selection_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "مكتبة الموسيقى للستوري",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = IndigoAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "API مباشر",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = IndigoAccent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "ابحث واختر مقطعاً موسيقياً واستمع للمعاينة قبل إرفاقه بقصتك",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                    )
                }

                IconButton(
                    onClick = {
                        stopPreviewPlayer()
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_music_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق مكتبة الموسيقى"
                    )
                }
            }

            // Search Field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("ابحث عن أغنية، فنان، أو نوع موسيقي...", fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = IndigoAccent)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = "مسح البحث")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        reloadTrigger++
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("music_search_input")
            )

            // Genre / Mood Filter Chips + Optional Local Audio Switch
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (onPickLocalAudioClick != null) {
                    item(key = "local_audio_shortcut") {
                        AssistChip(
                            onClick = {
                                stopPreviewPlayer()
                                onDismiss()
                                onPickLocalAudioClick()
                            },
                            label = { Text("من هاتفك", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("music_sheet_local_button")
                        )
                    }
                }

                items(MusicCategory.entries, key = { it.id }) { category ->
                    val isSelected = searchQuery.isBlank() && selectedCategory == category
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            searchQuery = ""
                            selectedCategory = category
                            reloadTrigger++
                        },
                        label = {
                            Text(
                                text = category.labelAr,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("music_category_${category.id}")
                    )
                }
            }

            // Music Results Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (val state = uiState) {
                    is MusicBrowserUiState.Loading -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = IndigoAccent)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "جاري جلب المقاطع من مزود الموسيقى...",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }

                    is MusicBrowserUiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = state.message,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    scope.launch { reloadTrigger++ }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إعادة المحاولة", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    is MusicBrowserUiState.Success -> {
                        if (state.tracks.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MusicOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "لم يتم العثور على نتائج مطابقة لبحثك.",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = {
                                        searchQuery = ""
                                        selectedCategory = MusicCategory.TRENDING
                                        reloadTrigger++
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("عرض الأغاني الرائجة")
                                }
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 20.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("music_tracks_list")
                            ) {
                                items(state.tracks, key = { it.id }) { track ->
                                    val isCurrentAttached = selectedTrackUri == track.previewUrl
                                    val isPlaying = playingTrackId == track.id
                                    val isPreparing = preparingTrackId == track.id
                                    MusicTrackRow(
                                        track = track,
                                        isPlaying = isPlaying,
                                        isPreparing = isPreparing,
                                        isAttached = isCurrentAttached,
                                        onTogglePreview = { toggleTrackPreview(track) },
                                        onAttachTrack = {
                                            stopPreviewPlayer()
                                            onTrackSelected(track)
                                            onDismiss()
                                        }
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

@Composable
private fun MusicTrackRow(
    track: MusicTrackItem,
    isPlaying: Boolean,
    isPreparing: Boolean,
    isAttached: Boolean,
    onTogglePreview: () -> Unit,
    onAttachTrack: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isAttached) IndigoAccent.copy(alpha = 0.12f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            1.dp,
            if (isAttached) IndigoAccent
            else if (isPlaying) EmeraldPrimary.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("music_track_${track.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Album Artwork with Live Play/Pause Overlay
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(IndigoAccent, Color(0xFF7C3AED))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (track.artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (isPlaying || isPreparing) 0.48f else 0.24f)),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = onTogglePreview,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("preview_track_${track.id}")
                    ) {
                        if (isPreparing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.PauseCircleFilled else Icons.Default.PlayCircleFilled,
                                contentDescription = if (isPlaying) "إيقاف المعاينة" else "استماع للمقطع",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }

            // Track Metadata
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = "0:30",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = track.providerName,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Select / Attach Button
            Button(
                onClick = onAttachTrack,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isAttached) EmeraldPrimary else IndigoAccent,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("select_track_${track.id}")
            ) {
                Icon(
                    imageVector = if (isAttached) Icons.Default.Check else Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isAttached) "مختارة" else "إرفاق",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
