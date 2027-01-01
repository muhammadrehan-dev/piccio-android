package com.piccio.app.ui.music

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.music.DailyMixDto
import com.piccio.app.core.music.JamSessionState
import com.piccio.app.core.music.JamTrack
import com.piccio.app.core.music.RepeatMode
import com.piccio.app.core.music.TopArtistDto
import com.piccio.app.data.model.ConversationSummary
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.bouncyClick
import com.piccio.app.ui.theme.glassSurface
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.Calendar

private data class MusicMood(val key: String, val label: String, val query: String)

private val MUSIC_MOODS = listOf(
    MusicMood("for_you", "For You", "top global hits songs 2026"),
    MusicMood("energize", "Energize", "upbeat pop dance hits"),
    MusicMood("chill", "Chill", "chill lofi night drive music"),
    MusicMood("focus", "Focus", "deep focus ambient instrumental"),
    MusicMood("workout", "Workout", "gym workout phonk hip hop"),
    MusicMood("desi", "Desi Hits", "top pakistani indian pop hits"),
    MusicMood("sad", "Sad", "emotional acoustic ballads"),
    MusicMood("offline", "Offline", ""),
    MusicMood("liked", "Liked", ""),
)

private val MusicCardBg = Color(0xFF15171C)
private val MusicCardElevated = Color(0xFF1C1F26)
private val MusicAccent = Color(0xFFECEFF4) // sleek minimal iOS white
private val MusicSoftWhite = Color(0xFFEAECEF)
private val MusicCyan = Color(0xFF5EEAD4)
private val MusicMuted = Color(0xFF8E939E)
private val MusicHeartRed = Color(0xFFFF453A)

/**
 * SimpMusic-inspired full Music Home screen crafted in Piccio's OLED Black & Electric Blue aesthetic.
 */
@Composable
fun MusicScreen(
    container: AppContainer,
    onOpenFullPlayer: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val jamState by container.jamEngine.state.collectAsState()
    val recentTracks by container.jamEngine.recentTracks.collectAsState()
    val likedTracks by container.jamEngine.likedTracks.collectAsState()
    val musicProfile by container.musicRepo.profile.collectAsState()
    val profileLoaded by container.musicRepo.profileLoaded.collectAsState()
    val feed by container.musicRepo.feed.collectAsState()
    val downloadedTracks by container.musicRepo.downloadedTracks.collectAsState()
    val cloudOfflineBookmarks by container.musicRepo.cloudOfflineBookmarks.collectAsState()
    val downloadProgress by container.musicRepo.downloadProgress.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedMood by remember { mutableStateOf(MUSIC_MOODS.first()) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<JamTrack>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    var moodTracks by remember { mutableStateOf<List<JamTrack>>(emptyList()) }
    var becauseTracks by remember { mutableStateOf<List<JamTrack>>(emptyList()) }
    var loadingMood by remember { mutableStateOf(true) }
    var loadingMixId by remember { mutableStateOf<String?>(null) }
    var showEditTasteDialog by remember { mutableStateOf(false) }
    var feedRefreshKey by remember { mutableStateOf(0) }

    val downloadedIds = remember(downloadedTracks) { downloadedTracks.map { it.track.trackId }.toSet() }
    val listenAgainMerged = remember(feed, recentTracks) {
        val cloud = feed?.listenAgain.orEmpty()
        (cloud + recentTracks).distinctBy { it.trackId }.take(14)
    }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late night vibes"
        }
    }

    // Sync user's cloud taste profile, feed, likes, history & offline index whenever Music opens
    LaunchedEffect(Unit) {
        container.musicRepo.syncAll()
    }

    // Resolve personalized Quick Picks + "Because You Listened To" OR selected mood chip
    LaunchedEffect(selectedMood.key, feed?.quickPicksSeeds, feed?.becauseYouListenedTo, feedRefreshKey) {
        if (selectedMood.key == "liked" || selectedMood.key == "offline") {
            loadingMood = false
            return@LaunchedEffect
        }
        loadingMood = true
        if (selectedMood.key == "for_you") {
            val seeds = feed?.quickPicksSeeds.orEmpty().filter { it.query.isNotBlank() }
            if (seeds.isNotEmpty()) {
                val resolved = runCatching {
                    coroutineScope {
                        val lists = seeds.take(3).mapIndexed { i, seed ->
                            async {
                                container.jamEngine.musicService.loadMoodTracks(
                                    moodKey = "seed_${seed.query.lowercase().hashCode()}_$i",
                                    query = seed.query,
                                    limit = 8,
                                )
                            }
                        }.awaitAll()
                        // Interleave round-robin so Quick Picks blends all top artists & genres naturally
                        val merged = mutableListOf<JamTrack>()
                        val maxLen = lists.maxOfOrNull { it.size } ?: 0
                        for (idx in 0 until maxLen) {
                            for (l in lists) {
                                l.getOrNull(idx)?.let { merged.add(it) }
                            }
                        }
                        merged.distinctBy { it.trackId }.take(20)
                    }
                }.getOrDefault(emptyList())
                moodTracks = if (resolved.isNotEmpty()) resolved else {
                    runCatching {
                        container.jamEngine.musicService.loadMoodTracks("for_you_fallback", selectedMood.query, 18)
                    }.getOrDefault(emptyList())
                }
            } else {
                moodTracks = runCatching {
                    container.jamEngine.musicService.loadMoodTracks("for_you_default", selectedMood.query, 18)
                }.getOrDefault(emptyList())
            }

            // Resolve "Because You Listened To [Anchor Artist]" shelf in background
            val anchorQuery = feed?.becauseYouListenedTo?.seedQuery?.takeIf { it.isNotBlank() }
            if (anchorQuery != null) {
                becauseTracks = runCatching {
                    container.jamEngine.musicService.loadMoodTracks(
                        moodKey = "because_${anchorQuery.lowercase().hashCode()}",
                        query = anchorQuery,
                        limit = 10,
                    )
                }.getOrDefault(emptyList())
            } else {
                becauseTracks = emptyList()
            }
        } else {
            moodTracks = runCatching {
                container.jamEngine.musicService.loadMoodTracks(selectedMood.key, selectedMood.query, 18)
            }.getOrDefault(emptyList())
        }
        loadingMood = false
    }

    fun executeSearch(q: String) {
        val trimmed = q.trim()
        if (trimmed.isEmpty()) {
            searchResults = emptyList()
            return
        }
        scope.launch {
            searching = true
            searchResults = runCatching {
                container.jamEngine.musicService.searchSongs(trimmed, 22)
            }.getOrDefault(emptyList())
            searching = false
            if (searchResults.isEmpty()) {
                onShowMessage("No songs found for \"$trimmed\"")
            }
        }
    }

    fun playTrackWithContext(track: JamTrack, contextList: List<JamTrack>, source: String = "music_tab") {
        container.voicePlayer.stop()
        val idx = contextList.indexOfFirst { it.trackId == track.trackId }
        val upNext = if (idx >= 0) contextList.drop(idx + 1) else contextList.filter { it.trackId != track.trackId }
        container.jamEngine.playSoloTrack(track, upNext, source = source)
    }

    fun playDailyMix(mix: DailyMixDto) {
        if (loadingMixId != null) return
        scope.launch {
            loadingMixId = mix.id.ifBlank { mix.title }
            val tracks = runCatching {
                val queries = mix.seedQueries.filter { it.isNotBlank() }.ifEmpty { listOf(mix.subtitle.ifBlank { mix.title }) }
                coroutineScope {
                    val lists = queries.take(3).mapIndexed { i, q ->
                        async {
                            container.jamEngine.musicService.loadMoodTracks(
                                moodKey = "mix_${mix.id}_${q.lowercase().hashCode()}_$i",
                                query = q,
                                limit = 8,
                            )
                        }
                    }.awaitAll()
                    val merged = mutableListOf<JamTrack>()
                    val maxLen = lists.maxOfOrNull { it.size } ?: 0
                    for (idx in 0 until maxLen) {
                        for (l in lists) {
                            l.getOrNull(idx)?.let { merged.add(it) }
                        }
                    }
                    merged.distinctBy { it.trackId }
                }
            }.getOrDefault(emptyList())
            loadingMixId = null
            if (tracks.isNotEmpty()) {
                playTrackWithContext(tracks.first(), tracks, source = "radio")
                onShowMessage("Playing ${mix.title} (${tracks.size} tracks)")
            } else {
                onShowMessage("Could not load ${mix.title}")
            }
        }
    }

    fun handleDownloadToggle(track: JamTrack) {
        if (downloadProgress.containsKey(track.trackId)) return
        scope.launch {
            if (downloadedIds.contains(track.trackId)) {
                container.musicRepo.removeOfflineDownload(track.trackId, removeFromCloud = true)
            } else {
                container.musicRepo.downloadTrackForOffline(track)
                    .onFailure { onShowMessage("Download failed: ${it.message}") }
            }
        }
    }

    val hasMiniPlayer = jamState.active && jamState.track != null
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPadding = navBottom + if (hasMiniPlayer) 186.dp else 112.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // 1. Minimal Dark iOS SimpMusic Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "HAZE",
                    color = Color.White.copy(alpha = 0.48f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.4.sp,
                )
                Text(
                    text = greeting,
                    color = Color.White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
            }
            if (jamState.isJamSynced) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onOpenFullPlayer)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MusicAccent),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Jam Live",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MusicCardBg)
                            .clickable { showEditTasteDialog = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Edit Music Taste",
                            tint = MusicSoftWhite,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(MusicCardBg)
                            .clickable { selectedMood = MUSIC_MOODS.last() }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Liked Songs",
                            tint = if (likedTracks.isNotEmpty()) MusicHeartRed else MusicMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "${likedTracks.size}",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // 2. Borderless minimal iOS Search Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF171A21))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search Music",
                tint = MusicMuted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search songs, artists, albums...",
                        color = MusicMuted,
                        fontSize = 14.5.sp,
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(MusicAccent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { executeSearch(searchQuery) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Search",
                    tint = MusicAccent,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable { executeSearch(searchQuery) },
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = MusicMuted,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable {
                            searchQuery = ""
                            searchResults = emptyList()
                        },
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 3. Authentic SimpMusic / Dark iOS Mood Chips (Crisp White active pill, dark smoked inactive)
        if (searchQuery.isBlank() || searchResults.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (mood in MUSIC_MOODS) {
                    val active = selectedMood.key == mood.key
                    Box(
                        modifier = Modifier
                            .height(33.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(if (active) Color.White else MusicCardBg)
                            .clickable { selectedMood = mood }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mood.label,
                            color = if (active) Color(0xFF0A0C10) else Color.White.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // 4. Main Content: Search Results OR SimpMusic Discovery Feed
        when {
            searching -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MusicAccent, strokeWidth = 2.dp)
                }
            }

            searchResults.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "sr_header") {
                        Text(
                            text = "RESULTS (${searchResults.size})",
                            color = MusicMuted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.7.sp,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    items(searchResults, key = { it.trackId }) { track ->
                        val isPlayingThis = jamState.active && jamState.track?.trackId == track.trackId
                        val isLiked = likedTracks.any { it.trackId == track.trackId }
                        MusicTrackRow(
                            track = track,
                            isCurrent = isPlayingThis,
                            isLiked = isLiked,
                            isDownloaded = downloadedIds.contains(track.trackId),
                            downloadProgress = downloadProgress[track.trackId],
                            onPlay = { playTrackWithContext(track, searchResults, source = "search") },
                            onToggleLike = { container.jamEngine.toggleLike(track) },
                            onToggleDownload = { handleDownloadToggle(track) },
                            onQueue = {
                                container.jamEngine.addToQueue(track)
                                onShowMessage("Added \"${track.title}\" to Up Next")
                            },
                        )
                    }
                }
            }

            selectedMood.key == "offline" -> {
                val localList = downloadedTracks.map { it.track }
                val missingCloud = cloudOfflineBookmarks.filter { it.trackId !in downloadedIds }
                if (localList.isEmpty() && missingCloud.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.OfflinePin, null, tint = MusicMuted, modifier = Modifier.size(46.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("No offline songs yet", color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tap the download icon on any track to play it with zero internet.",
                            color = MusicMuted,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (localList.isNotEmpty()) {
                            item(key = "off_hdr") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Downloaded (${localList.size})",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.12f))
                                            .clickable { playTrackWithContext(localList.first(), localList, source = "offline") }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text("Play Offline", color = Color(0xFFECEFF4), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            items(localList, key = { "loc_${it.trackId}" }) { track ->
                                val isCurrent = jamState.active && jamState.track?.trackId == track.trackId
                                MusicTrackRow(
                                    track = track,
                                    isCurrent = isCurrent,
                                    isLiked = likedTracks.any { it.trackId == track.trackId },
                                    isDownloaded = true,
                                    downloadProgress = downloadProgress[track.trackId],
                                    onPlay = { playTrackWithContext(track, localList, source = "offline") },
                                    onToggleLike = { container.jamEngine.toggleLike(track) },
                                    onToggleDownload = { handleDownloadToggle(track) },
                                    onQueue = {
                                        container.jamEngine.addToQueue(track)
                                        onShowMessage("Added \"${track.title}\" to Up Next")
                                    },
                                )
                            }
                        }
                        if (missingCloud.isNotEmpty()) {
                            item(key = "cloud_off_hdr") {
                                Text(
                                    text = "SYNCED FROM OTHER DEVICES (${missingCloud.size})",
                                    color = MusicMuted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.7.sp,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                                )
                            }
                            items(missingCloud, key = { "cld_${it.trackId}" }) { track ->
                                val isCurrent = jamState.active && jamState.track?.trackId == track.trackId
                                MusicTrackRow(
                                    track = track,
                                    isCurrent = isCurrent,
                                    isLiked = likedTracks.any { it.trackId == track.trackId },
                                    isDownloaded = false,
                                    downloadProgress = downloadProgress[track.trackId],
                                    onPlay = { playTrackWithContext(track, missingCloud, source = "music_tab") },
                                    onToggleLike = { container.jamEngine.toggleLike(track) },
                                    onToggleDownload = { handleDownloadToggle(track) },
                                    onQueue = {
                                        container.jamEngine.addToQueue(track)
                                        onShowMessage("Added \"${track.title}\" to Up Next")
                                    },
                                )
                            }
                        }
                    }
                }
            }

            selectedMood.key == "liked" -> {
                if (likedTracks.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.FavoriteBorder, null, tint = MusicMuted, modifier = Modifier.size(46.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("No liked songs yet", color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tap the heart icon on any song to build your offline-saved Favorites library.",
                            color = MusicMuted,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "liked_hdr") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Liked Songs (${likedTracks.size})",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .clickable { playTrackWithContext(likedTracks.first(), likedTracks) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text("Play All", color = Color(0xFFECEFF4), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        items(likedTracks, key = { it.trackId }) { track ->
                            val isCurrent = jamState.active && jamState.track?.trackId == track.trackId
                            MusicTrackRow(
                                track = track,
                                isCurrent = isCurrent,
                                isLiked = true,
                                isDownloaded = downloadedIds.contains(track.trackId),
                                downloadProgress = downloadProgress[track.trackId],
                                onPlay = { playTrackWithContext(track, likedTracks) },
                                onToggleLike = { container.jamEngine.toggleLike(track) },
                                onToggleDownload = { handleDownloadToggle(track) },
                                onQueue = {
                                    container.jamEngine.addToQueue(track)
                                    onShowMessage("Added \"${track.title}\" to Up Next")
                                },
                            )
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // Section A: SimpMusic Signature 3-Row Horizontal Quick Picks Grid
                    item(key = "quick_picks") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = if (selectedMood.key == "for_you") {
                                            feed?.quickPicksSeeds?.firstOrNull()?.reason?.uppercase()
                                                ?: "PERSONALIZED FOR YOUR TASTE"
                                        } else {
                                            "START RADIO FROM A SONG"
                                        },
                                        color = MusicMuted,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                    )
                                    Text(
                                        text = if (selectedMood.key == "for_you") "Quick Picks" else selectedMood.label,
                                        color = Color.White,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                if (moodTracks.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MusicCardElevated)
                                            .clickable { playTrackWithContext(moodTracks.first(), moodTracks) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text("Play All", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            if (loadingMood) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(176.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(color = MusicAccent, strokeWidth = 2.dp)
                                }
                            } else if (moodTracks.isEmpty()) {
                                Text(
                                    text = "Search any song above to start streaming.",
                                    color = MusicMuted,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            } else {
                                val columns = remember(moodTracks) { moodTracks.take(12).chunked(3) }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(columns) { colTracks ->
                                        Column(
                                            modifier = Modifier.width(284.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            colTracks.forEach { track ->
                                                val isCur = jamState.active && jamState.track?.trackId == track.trackId
                                                val isLiked = likedTracks.any { it.trackId == track.trackId }
                                                MusicTrackRow(
                                                    track = track,
                                                    isCurrent = isCur,
                                                    isLiked = isLiked,
                                                    isDownloaded = downloadedIds.contains(track.trackId),
                                                    downloadProgress = downloadProgress[track.trackId],
                                                    onPlay = { playTrackWithContext(track, moodTracks) },
                                                    onToggleLike = { container.jamEngine.toggleLike(track) },
                                                    onToggleDownload = { handleDownloadToggle(track) },
                                                    onQueue = {
                                                        container.jamEngine.addToQueue(track)
                                                        onShowMessage("Added \"${track.title}\" to Up Next")
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section B: Spotify-style Daily Mixes & Discover Weekly (from /api/v1/music/feed)
                    val dailyMixes = feed?.dailyMixes.orEmpty()
                    if (selectedMood.key == "for_you" && dailyMixes.isNotEmpty()) {
                        item(key = "daily_mixes") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Made For You",
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "Edit Taste",
                                        color = MusicMuted,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.clickable { showEditTasteDialog = true },
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(dailyMixes.indices.toList(), key = { "mix_${dailyMixes[it].id}_$it" }) { idx ->
                                        val mix = dailyMixes[idx]
                                        val mixKey = mix.id.ifBlank { mix.title }
                                        DailyMixCard(
                                            mix = mix,
                                            index = idx,
                                            isLoading = loadingMixId == mixKey,
                                            onClick = { playDailyMix(mix) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section C: Listen Again (Synced from backend history + local recents)
                    if (listenAgainMerged.isNotEmpty()) {
                        item(key = "recently_played") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Listen Again",
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(listenAgainMerged.take(12), key = { "rec_${it.trackId}" }) { track ->
                                        val isCur = jamState.active && jamState.track?.trackId == track.trackId
                                        SquareAlbumCard(
                                            track = track,
                                            isCurrent = isCur,
                                            onClick = { playTrackWithContext(track, listenAgainMerged) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section D: Because You Listened To [Anchor Artist]
                    val anchor = feed?.becauseYouListenedTo
                    if (selectedMood.key == "for_you" && anchor != null && becauseTracks.isNotEmpty()) {
                        item(key = "because_you_listened") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    Text(
                                        text = "BECAUSE YOU LISTENED TO",
                                        color = MusicMuted,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                    )
                                    Text(
                                        text = anchor.anchorArtist.ifBlank { anchor.anchorTrack },
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(becauseTracks, key = { "bec_${it.trackId}" }) { track ->
                                        val isCur = jamState.active && jamState.track?.trackId == track.trackId
                                        SquareAlbumCard(
                                            track = track,
                                            isCurrent = isCur,
                                            onClick = { playTrackWithContext(track, becauseTracks, source = "radio") },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section E: Collaborative Filtering Picks (Popular With Listeners Like You)
                    val collab = feed?.collaborativePicks.orEmpty()
                    if (selectedMood.key == "for_you" && collab.isNotEmpty()) {
                        item(key = "collab_picks") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    Text(
                                        text = "LISTENERS WITH YOUR TASTE LOVE",
                                        color = MusicMuted,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                    )
                                    Text(
                                        text = "Picked For You",
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(collab, key = { "col_${it.trackId}" }) { track ->
                                        val isCur = jamState.active && jamState.track?.trackId == track.trackId
                                        SquareAlbumCard(
                                            track = track,
                                            isCurrent = isCur,
                                            onClick = { playTrackWithContext(track, collab, source = "radio") },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section F: Your Top Artists (tap any artist to play their songs)
                    val topArtists = feed?.topArtists.orEmpty()
                    if (selectedMood.key == "for_you" && topArtists.isNotEmpty()) {
                        item(key = "top_artists") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Your Top Artists",
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(topArtists, key = { "art_${it.name.lowercase()}" }) { artist ->
                                        TopArtistCircleItem(
                                            artist = artist,
                                            musicService = container.musicService,
                                            onClick = {
                                                searchQuery = artist.name
                                                executeSearch(artist.name)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section G: More Picks / Recommended Mix
                    if (moodTracks.size > 6) {
                        val featured = moodTracks.drop(6)
                        item(key = "featured_cards") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Recommended Mix",
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(featured, key = { "feat_${it.trackId}" }) { track ->
                                        val isCur = jamState.active && jamState.track?.trackId == track.trackId
                                        SquareAlbumCard(
                                            track = track,
                                            isCurrent = isCur,
                                            onClick = { playTrackWithContext(track, featured) },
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

    // First-time Spotify-style taste onboarding (auto-opens once per account, or on Tune tap)
    val mustShowFirstTimeOnboarding = profileLoaded && musicProfile?.onboardingCompleted == false
    if (mustShowFirstTimeOnboarding || showEditTasteDialog) {
        MusicTasteOnboardingDialog(
            container = container,
            initialProfile = musicProfile,
            allowDismiss = showEditTasteDialog && !mustShowFirstTimeOnboarding,
            onCompleted = {
                showEditTasteDialog = false
                feedRefreshKey++
            },
            onDismiss = { showEditTasteDialog = false },
            onShowMessage = onShowMessage,
        )
    }
}

@Composable
private fun DailyMixCard(
    mix: DailyMixDto,
    index: Int,
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    // Sleek dark monochrome iOS cards (inspired by SimpMusic / Apple Music dark mode, minimal blue)
    val gradients = listOf(
        listOf(Color(0xFF1D2026), Color(0xFF111317)),
        listOf(Color(0xFF1A2226), Color(0xFF101316)),
        listOf(Color(0xFF201E28), Color(0xFF111216)),
    )
    val colors = gradients[index % gradients.size]
    Column(
        modifier = Modifier
            .width(160.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Brush.linearGradient(colors))
            .bouncyClick(pressedScale = 0.96f, onClick = onClick)
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFFD6DBE4), modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color(0xFFECEFF4), strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                } else {
                    Icon(Icons.Rounded.PlayArrow, "Play Mix", tint = Color(0xFFECEFF4), modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = mix.title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = mix.subtitle.ifBlank { "Tailored to your taste" },
            color = MusicMuted,
            fontSize = 11.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun TopArtistCircleItem(
    artist: TopArtistDto,
    musicService: com.piccio.app.core.music.InnerTubeMusicService,
    onClick: () -> Unit,
) {
    val initials = remember(artist.name) {
        artist.name.trim().split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifBlank { "?" }
    }
    var resolvedArt by remember(artist.name, artist.artworkUrl) {
        mutableStateOf(
            artist.artworkUrl?.takeIf { it.isNotBlank() }
                ?: musicService.getCachedArtistArtwork(artist.name),
        )
    }
    LaunchedEffect(artist.name) {
        if (resolvedArt.isNullOrBlank()) {
            resolvedArt = musicService.resolveArtistArtwork(artist.name)
        }
    }
    Column(
        modifier = Modifier
            .width(84.dp)
            .bouncyClick(pressedScale = 0.95f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(74.dp)
                .clip(CircleShape)
                .background(MusicCardElevated)
                .border(0.6.dp, Color.White.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (!resolvedArt.isNullOrBlank()) {
                AsyncImage(
                    model = resolvedArt,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
            } else {
                Text(initials, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = artist.name,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MusicTrackRow(
    track: JamTrack,
    isCurrent: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDownload: (() -> Unit)? = null,
    onQueue: () -> Unit,
) {
    // Borderless SimpMusic-style dark iOS track row (zero heavy box outlines!)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCurrent) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onPlay)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MusicCardElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (!track.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Rounded.MusicNote, null, tint = MusicMuted, modifier = Modifier.size(22.dp))
            }
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) MusicAccent else Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = when {
                    downloadProgress != null -> "Downloading ${(downloadProgress * 100).toInt()}% • ${track.artist}"
                    else -> buildString {
                        append(track.artist)
                        if (track.durationMs > 0L) append(" • ${formatMusicMs(track.durationMs)}")
                        if (isDownloaded) append(" • Offline")
                    }
                },
                color = if (downloadProgress != null) Color.White.copy(alpha = 0.85f) else MusicMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onToggleDownload != null) {
            IconButton(onClick = onToggleDownload, modifier = Modifier.size(30.dp)) {
                when {
                    downloadProgress != null -> {
                        CircularProgressIndicator(
                            progress = { downloadProgress.coerceIn(0.05f, 1f) },
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    isDownloaded -> {
                        Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = "Downloaded Offline",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download for Offline",
                            tint = MusicMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Like",
                tint = if (isLiked) MusicHeartRed else MusicMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onQueue, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add to Queue",
                tint = MusicMuted,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun SquareAlbumCard(
    track: JamTrack,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(136.dp)
            .bouncyClick(pressedScale = 0.96f, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(136.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MusicCardElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (!track.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Rounded.MusicNote, null, tint = MusicMuted, modifier = Modifier.size(36.dp))
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC121418)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = track.title,
            color = if (isCurrent) MusicAccent else Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            color = MusicMuted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Minimal Dark iOS SimpMusic Mini-Player docked cleanly above the 5-tab footer.
 */
@Composable
fun SimpMusicMiniPlayer(
    jamState: JamSessionState,
    isLiked: Boolean,
    onExpand: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = jamState.track ?: return
    val progress = if (jamState.durationMs > 0L) {
        (jamState.positionMs.toFloat() / jamState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Color(0xF515181F))
            .clickable(onClick = onExpand),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 9.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MusicCardElevated),
                contentAlignment = Alignment.Center,
            ) {
                if (!track.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Rounded.MusicNote, null, tint = MusicMuted, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        jamState.isBuffering -> "Buffering..."
                        jamState.isJamSynced -> "Jam Live • ${track.artist}"
                        else -> track.artist
                    },
                    color = if (jamState.isJamSynced) MusicAccent else MusicMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onToggleLike, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (isLiked) MusicHeartRed else MusicMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(34.dp)) {
                if (jamState.isBuffering) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = if (jamState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play Pause",
                        tint = Color.White,
                        modifier = Modifier.size(23.dp),
                    )
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Close, "Close", tint = MusicMuted, modifier = Modifier.size(17.dp))
            }
        }
        // Thin clean white iOS progress strip along the bottom edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.85f)),
            )
        }
    }
}

/**
 * Full-Screen SimpMusic Expressive Now Playing Player (Black OLED + Deep Blue Radial Glow + Jam with Chat).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenMusicPlayerDialog(
    container: AppContainer,
    conversations: List<ConversationSummary>,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val jamState by container.jamEngine.state.collectAsState()
    val likedTracks by container.jamEngine.likedTracks.collectAsState()
    val downloadedTracks by container.musicRepo.downloadedTracks.collectAsState()
    val downloadProgress by container.musicRepo.downloadProgress.collectAsState()
    val scope = rememberCoroutineScope()
    val track = jamState.track

    var seeking by remember { mutableStateOf(false) }
    var sliderVal by remember { mutableFloatStateOf(0f) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showJamPicker by remember { mutableStateOf(false) }

    LaunchedEffect(track) {
        if (track == null || !jamState.active) onDismiss()
    }

    LaunchedEffect(jamState.positionMs, jamState.durationMs, seeking) {
        if (!seeking) {
            val dur = jamState.durationMs.coerceAtLeast(1L)
            sliderVal = (jamState.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }
    }

    if (track == null) return
    val isLiked = likedTracks.any { it.trackId == track.trackId }
    val isDownloaded = downloadedTracks.any { it.track.trackId == track.trackId }
    val trackDlProgress = downloadProgress[track.trackId]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090B0E)),
        ) {
            // Subtle Apple Music-style ambient artwork glow (real blur on Android 12+, refined dark obsidian gradient on API < 31)
            if (!track.artworkUrl.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(64.dp),
                    alpha = 0.28f,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC12151C),
                                Color(0xEE0B0D12),
                                Color(0xFF07090C),
                            ),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Minimal iOS Now Playing Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimize",
                            tint = Color(0xFFD6DBE4),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (jamState.isJamSynced) "JAMMING LIVE" else "PICCIO HAZE",
                            color = if (jamState.isJamSynced) Color(0xFF5EEAD4) else MusicMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (jamState.isJamSynced) PiccioColors.Danger.copy(alpha = 0.16f)
                                else Color.White.copy(alpha = 0.08f),
                            )
                            .clickable {
                                if (jamState.isJamSynced) {
                                    container.jamEngine.sendControl(jamState.peerUserId, jamState.groupId, "stop")
                                    onShowMessage("Music jam stopped")
                                    onDismiss()
                                } else {
                                    showJamPicker = true
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (jamState.isJamSynced) Icons.Rounded.Close else Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = if (jamState.isJamSynced) PiccioColors.Danger else Color(0xFFD6DBE4),
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (jamState.isJamSynced) "Stop" else "Jam",
                            color = if (jamState.isJamSynced) PiccioColors.Danger else Color(0xFFECEFF4),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Spacer(Modifier.weight(0.55f))

                // Crisp Apple Music-proportioned Album Artwork
                Box(
                    modifier = Modifier
                        .size(286.dp)
                        .shadow(28.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF181B22)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!track.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = track.artworkUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            Icons.Rounded.MusicNote,
                            null,
                            tint = Color(0xFFD6DBE4).copy(alpha = 0.6f),
                            modifier = Modifier.size(64.dp),
                        )
                    }
                }

                Spacer(Modifier.weight(0.55f))

                // Title, Artist & Minimal Action Icons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = Color(0xFFECEFF4),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = track.artist,
                            color = MusicMuted,
                            fontSize = 14.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (trackDlProgress != null) return@IconButton
                            scope.launch {
                                if (isDownloaded) {
                                    container.musicRepo.removeOfflineDownload(track.trackId, removeFromCloud = true)
                                } else {
                                    container.musicRepo.downloadTrackForOffline(track)
                                        .onFailure { onShowMessage("Download failed: ${it.message}") }
                                }
                            }
                        },
                        modifier = Modifier.size(38.dp),
                    ) {
                        when {
                            trackDlProgress != null -> CircularProgressIndicator(
                                progress = { trackDlProgress.coerceIn(0.05f, 1f) },
                                color = Color(0xFF5EEAD4),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )

                            isDownloaded -> Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = "Downloaded Offline",
                                tint = Color(0xFF5EEAD4),
                                modifier = Modifier.size(21.dp),
                            )

                            else -> Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download for Offline",
                                tint = Color(0xFFD6DBE4).copy(alpha = 0.78f),
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { container.jamEngine.toggleLike(track) },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isLiked) MusicHeartRed else Color(0xFFD6DBE4).copy(alpha = 0.78f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                if (!jamState.error.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = jamState.error!!,
                        color = PiccioColors.Danger,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(18.dp))

                // Custom Sleek Apple Music iOS Scrubber (no chunky Material3 slider)
                val shownPositionMs = if (seeking) {
                    (sliderVal * jamState.durationMs.coerceAtLeast(1L)).toLong()
                } else {
                    jamState.positionMs
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .pointerInput(track.trackId, jamState.durationMs) {
                            detectTapGestures { offset ->
                                if (size.width > 0) {
                                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    sliderVal = frac
                                    val target = (frac * jamState.durationMs.coerceAtLeast(1L)).toLong()
                                    container.jamEngine.seekTo(target)
                                }
                            }
                        }
                        .pointerInput(track.trackId, jamState.durationMs) {
                            detectHorizontalDragGestures(
                                onDragStart = { seeking = true },
                                onDragEnd = {
                                    seeking = false
                                    val target = (sliderVal * jamState.durationMs.coerceAtLeast(1L)).toLong()
                                    container.jamEngine.seekTo(target)
                                },
                                onDragCancel = { seeking = false },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    if (size.width > 0) {
                                        sliderVal = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val trackHeight = if (seeking) 5.dp else 3.5.dp
                    val frac = sliderVal.coerceIn(0f, 1f)
                    val thumbSize = if (seeking) 12.dp else 8.dp
                    val thumbOffsetX = ((maxWidth - thumbSize) * frac).coerceAtLeast(0.dp)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(trackHeight)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(frac)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Color(0xFFECEFF4)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .offset(x = thumbOffsetX)
                            .size(thumbSize)
                            .clip(CircleShape)
                            .background(Color(0xFFECEFF4)),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(formatMusicMs(shownPositionMs), color = MusicMuted, fontSize = 11.sp)
                    Text(formatMusicMs(jamState.durationMs), color = MusicMuted, fontSize = 11.sp)
                }

                Spacer(Modifier.height(18.dp))

                // Minimal Apple Music iOS Transport Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { container.jamEngine.toggleShuffle() },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (jamState.isShuffle) Color(0xFFECEFF4) else Color.White.copy(alpha = 0.38f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(3.5.dp)
                                .clip(CircleShape)
                                .background(if (jamState.isShuffle) Color(0xFFECEFF4) else Color.Transparent),
                        )
                    }
                    IconButton(
                        onClick = { container.jamEngine.skipPrevious() },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            "Previous",
                            tint = Color(0xFFECEFF4),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFECEFF4))
                            .clickable { container.jamEngine.togglePlayPause() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (jamState.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Color(0xFF0A0C10),
                                strokeWidth = 2.2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = if (jamState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play Pause",
                                tint = Color(0xFF0A0C10),
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { container.jamEngine.skipNext() },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            "Next",
                            tint = Color(0xFFECEFF4),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { container.jamEngine.cycleRepeatMode() },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = if (jamState.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (jamState.repeatMode != RepeatMode.OFF) Color(0xFFECEFF4) else Color.White.copy(alpha = 0.38f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(3.5.dp)
                                .clip(CircleShape)
                                .background(if (jamState.repeatMode != RepeatMode.OFF) Color(0xFFECEFF4) else Color.Transparent),
                        )
                    }
                }

                Spacer(Modifier.weight(0.55f))

                // Borderless Minimal Frosted Queue Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable { showQueueSheet = true }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            null,
                            tint = Color(0xFFD6DBE4),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = "Up Next (${jamState.queue.size})",
                            color = Color(0xFFECEFF4),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Text(
                        text = jamState.queue.firstOrNull()?.title ?: "Queue empty",
                        color = MusicMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = Color(0xFA14161B),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                )
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
            ) {
                Text("Up Next", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                if (jamState.queue.isEmpty()) {
                    Text("No upcoming tracks in queue.", color = MusicMuted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 20.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(jamState.queue, key = { "q_${it.trackId}" }) { qTrack ->
                            MusicTrackRow(
                                track = qTrack,
                                isCurrent = false,
                                isLiked = likedTracks.any { it.trackId == qTrack.trackId },
                                onPlay = {
                                    val rest = jamState.queue.dropWhile { it.trackId != qTrack.trackId }.drop(1)
                                    container.jamEngine.playSoloTrack(qTrack, rest)
                                    showQueueSheet = false
                                },
                                onToggleLike = { container.jamEngine.toggleLike(qTrack) },
                                onQueue = {},
                            )
                        }
                    }
                }
            }
        }
    }

    if (showJamPicker) {
        ModalBottomSheet(
            onDismissRequest = { showJamPicker = false },
            containerColor = Color(0xF512151C),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
            ) {
                Text("Jam With Chat or Group", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Sync \"${track.title}\" live with a friend or group.",
                    color = MusicMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MusicCardBg),
                ) {
                    items(conversations, key = { it.conversationId }) { conv ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showJamPicker = false
                                    container.jamEngine.startJam(
                                        recipientUserId = if (conv.isGroup) null else conv.peerUserId,
                                        groupId = if (conv.isGroup) conv.groupId else null,
                                        track = track,
                                        positionMs = jamState.positionMs,
                                    )
                                    onShowMessage("Jamming \"${track.title}\" in ${conv.title}")
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = conv.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (conv.isGroup) "Group" else "DM",
                                color = MusicMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                    }
                }
            }
        }
    }
}

private fun formatMusicMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}
