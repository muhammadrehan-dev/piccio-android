package com.piccio.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.music.JamTrack
import com.piccio.app.ui.music.MusicTasteOnboardingDialog
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.launch

private val LibCardBg = Color(0xFF14171D)
private val LibElevated = Color(0xFF1A1F29)
private val LibAccent = PiccioColors.IosBlue
private val LibCyan = Color(0xFF7CEEFF)
private val LibMuted = Color(0xFF8E95A3)

/**
 * Settings -> Music Library & Taste Hub:
 * 0: History (cloud-synced listening history)
 * 1: Liked Songs (cloud-synced across Android & Piccio Web)
 * 2: Offline / Downloads (local playable audio + cloud-synced offline bookmarks)
 * 3: Taste Profile (languages, genres, favorite artists & top affinity artists)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicLibraryScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val profile by container.musicRepo.profile.collectAsState()
    val feed by container.musicRepo.feed.collectAsState()
    val history by container.musicRepo.history.collectAsState()
    val likedTracks by container.musicRepo.likedTracks.collectAsState()
    val downloadedTracks by container.musicRepo.downloadedTracks.collectAsState()
    val cloudOffline by container.musicRepo.cloudOfflineBookmarks.collectAsState()
    val downloadProgress by container.musicRepo.downloadProgress.collectAsState()
    val isSyncing by container.musicRepo.isSyncing.collectAsState()
    val jamState by container.jamEngine.state.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditTaste by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmClearDownloads by remember { mutableStateOf(false) }
    var bulkDownloading by remember { mutableStateOf(false) }

    val downloadedIds = remember(downloadedTracks) { downloadedTracks.map { it.track.trackId }.toSet() }
    val missingCloudOffline = remember(cloudOffline, downloadedIds) {
        cloudOffline.filter { it.trackId !in downloadedIds }
    }

    LaunchedEffect(Unit) {
        container.musicRepo.syncAll()
    }

    fun playTrackList(track: JamTrack, list: List<JamTrack>, source: String) {
        container.voicePlayer.stop()
        val idx = list.indexOfFirst { it.trackId == track.trackId }
        val upNext = if (idx >= 0) list.drop(idx + 1) else list.filter { it.trackId != track.trackId }
        container.jamEngine.playSoloTrack(track, upNext, source = source)
        onShowMessage("Playing \"${track.title}\"")
    }

    fun toggleDownload(track: JamTrack) {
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

    Box(modifier = Modifier.fillMaxSize()) {
        GlassAmbientBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Music Library & Taste",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Synced across your phones & Piccio Web",
                        color = LibMuted,
                        fontSize = 12.sp,
                    )
                }
                IconButton(
                    onClick = { scope.launch { container.musicRepo.syncAll() } },
                    enabled = !isSyncing,
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = LibAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, "Sync Library", tint = LibAccent)
                    }
                }
            }

            // 4-Segment Control: History | Liked | Offline | Taste
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LibCardBg)
                    .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val tabs = listOf(
                    "History" to history.size,
                    "Liked" to likedTracks.size,
                    "Offline" to downloadedTracks.size,
                    "Taste" to (profile?.favoriteArtists?.size ?: 0),
                )
                tabs.forEachIndexed { idx, (label, count) ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) LibAccent.copy(alpha = 0.25f) else Color.Transparent)
                            .clickable { selectedTab = idx },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (idx < 3 && count > 0) "$label ($count)" else label,
                            color = if (active) Color.White else LibMuted,
                            fontSize = 11.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            when (selectedTab) {
                // TAB 0: Listening History
                0 -> {
                    if (history.isEmpty()) {
                        LibraryEmptyState(
                            icon = Icons.Rounded.History,
                            title = "No listening history yet",
                            subtitle = "Songs you play on Android or Piccio Web appear here and train your recommendation feed.",
                        )
                    } else {
                        val allTracks = remember(history) { history.map { it.toJamTrack() } }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "hist_actions") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "RECENT PLAYS (${history.size})",
                                        color = LibMuted,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.7.sp,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(PiccioColors.Danger.copy(alpha = 0.14f))
                                            .clickable { confirmClearHistory = true }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.DeleteSweep, null, tint = PiccioColors.Danger, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Clear All", color = PiccioColors.Danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            items(history, key = { it.id.ifBlank { "${it.trackId}_${it.playedAt}" } }) { item ->
                                val track = item.toJamTrack()
                                val isCur = jamState.active && jamState.track?.trackId == item.trackId
                                val meta = buildString {
                                    append(item.artist)
                                    if (item.completed) append(" • Completed")
                                    else if (item.skipped) append(" • Skipped")
                                    if (item.source == "jam") append(" • Jam")
                                    else if (item.source == "offline") append(" • Offline")
                                }
                                LibraryTrackItemRow(
                                    track = track,
                                    subtitle = meta,
                                    isCurrent = isCur,
                                    isDownloaded = item.trackId in downloadedIds,
                                    downloadProgress = downloadProgress[item.trackId],
                                    onPlay = { playTrackList(track, allTracks, source = "music_tab") },
                                    onToggleDownload = { toggleDownload(track) },
                                    trailingIcon = Icons.Outlined.DeleteOutline,
                                    trailingTint = LibMuted,
                                    onTrailingClick = {
                                        if (item.id.isNotBlank()) {
                                            scope.launch {
                                                runCatching { container.musicRepo.deleteHistoryItem(item.id) }
                                                    .onFailure { onShowMessage("Remove failed: ${it.message}") }
                                            }
                                        }
                                    },
                                )
                            }
                            item { Spacer(Modifier.height(24.dp)) }
                        }
                    }
                }

                // TAB 1: Liked Songs
                1 -> {
                    if (likedTracks.isEmpty()) {
                        LibraryEmptyState(
                            icon = Icons.Rounded.FavoriteBorder,
                            title = "No liked songs yet",
                            subtitle = "Heart any song in Piccio Haze or Piccio Web to keep it synced here.",
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "liked_top") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "LIKED SONGS (${likedTracks.size})",
                                        color = LibMuted,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.7.sp,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(LibAccent)
                                            .clickable { playTrackList(likedTracks.first(), likedTracks, source = "music_tab") }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play All", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            items(likedTracks, key = { "lk_${it.trackId}" }) { track ->
                                val isCur = jamState.active && jamState.track?.trackId == track.trackId
                                LibraryTrackItemRow(
                                    track = track,
                                    subtitle = buildString {
                                        append(track.artist)
                                        if (track.durationMs > 0L) append(" • ${formatDuration(track.durationMs)}")
                                    },
                                    isCurrent = isCur,
                                    isDownloaded = track.trackId in downloadedIds,
                                    downloadProgress = downloadProgress[track.trackId],
                                    onPlay = { playTrackList(track, likedTracks, source = "music_tab") },
                                    onToggleDownload = { toggleDownload(track) },
                                    trailingIcon = Icons.Rounded.Favorite,
                                    trailingTint = LibAccent,
                                    onTrailingClick = { container.jamEngine.toggleLike(track) },
                                )
                            }
                            item { Spacer(Modifier.height(24.dp)) }
                        }
                    }
                }

                // TAB 2: Downloaded & Offline Songs
                2 -> {
                    val totalMb = remember(downloadedTracks) {
                        val bytes = downloadedTracks.sumOf { it.sizeBytes }
                        "%.1f MB".format(bytes / (1024.0 * 1024.0))
                    }
                    if (downloadedTracks.isEmpty() && missingCloudOffline.isEmpty()) {
                        LibraryEmptyState(
                            icon = Icons.Rounded.OfflinePin,
                            title = "No downloaded songs",
                            subtitle = "Download tracks from Piccio Haze to listen anywhere with zero internet.",
                        )
                    } else {
                        val localTracks = remember(downloadedTracks) { downloadedTracks.map { it.track } }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "storage_card") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(LibCardBg)
                                        .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column {
                                        Text(
                                            text = "${downloadedTracks.size} Downloaded • $totalMb",
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "Stored privately on this device for offline playback",
                                            color = LibMuted,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    if (downloadedTracks.isNotEmpty()) {
                                        Text(
                                            text = "Clear",
                                            color = PiccioColors.Danger,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { confirmClearDownloads = true }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }

                            if (localTracks.isNotEmpty()) {
                                item(key = "play_off_hdr") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "READY OFFLINE",
                                            color = LibCyan,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.7.sp,
                                        )
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(LibAccent)
                                                .clickable { playTrackList(localTracks.first(), localTracks, source = "offline") }
                                                .padding(horizontal = 12.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Play Offline", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                items(downloadedTracks, key = { "dl_${it.track.trackId}" }) { item ->
                                    val sizeMb = "%.1f MB".format(item.sizeBytes / (1024.0 * 1024.0))
                                    val isCur = jamState.active && jamState.track?.trackId == item.track.trackId
                                    LibraryTrackItemRow(
                                        track = item.track,
                                        subtitle = "${item.track.artist} • $sizeMb • Offline",
                                        isCurrent = isCur,
                                        isDownloaded = true,
                                        downloadProgress = null,
                                        onPlay = { playTrackList(item.track, localTracks, source = "offline") },
                                        onToggleDownload = null,
                                        trailingIcon = Icons.Outlined.DeleteOutline,
                                        trailingTint = PiccioColors.Danger,
                                        onTrailingClick = {
                                            scope.launch {
                                                container.musicRepo.removeOfflineDownload(item.track.trackId, removeFromCloud = true)
                                                onShowMessage("Deleted \"${item.track.title}\"")
                                            }
                                        },
                                    )
                                }
                            }

                            if (missingCloudOffline.isNotEmpty()) {
                                item(key = "cloud_restore_hdr") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "SAVED ON ANOTHER DEVICE (${missingCloudOffline.size})",
                                            color = LibMuted,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.7.sp,
                                        )
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(LibAccent.copy(alpha = 0.22f))
                                                .border(0.7.dp, LibAccent, RoundedCornerShape(14.dp))
                                                .clickable(enabled = !bulkDownloading) {
                                                    scope.launch {
                                                        bulkDownloading = true
                                                        var ok = 0
                                                        for (tr in missingCloudOffline) {
                                                            if (container.musicRepo.downloadTrackForOffline(tr).isSuccess) ok++
                                                        }
                                                        bulkDownloading = false
                                                        onShowMessage("Downloaded $ok offline song(s) to this device")
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (bulkDownloading) {
                                                CircularProgressIndicator(
                                                    color = LibCyan,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            } else {
                                                Icon(Icons.Rounded.CloudDownload, null, tint = LibCyan, modifier = Modifier.size(15.dp))
                                            }
                                            Spacer(Modifier.width(5.dp))
                                            Text("Download All", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                items(missingCloudOffline, key = { "mc_${it.trackId}" }) { track ->
                                    val isCur = jamState.active && jamState.track?.trackId == track.trackId
                                    LibraryTrackItemRow(
                                        track = track,
                                        subtitle = "${track.artist} • Tap download to store locally",
                                        isCurrent = isCur,
                                        isDownloaded = false,
                                        downloadProgress = downloadProgress[track.trackId],
                                        onPlay = { playTrackList(track, missingCloudOffline, source = "music_tab") },
                                        onToggleDownload = { toggleDownload(track) },
                                        trailingIcon = Icons.Outlined.DeleteOutline,
                                        trailingTint = LibMuted,
                                        onTrailingClick = {
                                            scope.launch {
                                                container.musicRepo.removeOfflineDownload(track.trackId, removeFromCloud = true)
                                            }
                                        },
                                    )
                                }
                            }
                            item { Spacer(Modifier.height(24.dp)) }
                        }
                    }
                }

                // TAB 3: Taste Profile & Algorithm Insights
                else -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Edit Taste Action Card
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(LibAccent.copy(alpha = 0.16f))
                                .border(0.9.dp, LibAccent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                                .clickable { showEditTaste = true }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LibAccent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Tune, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Edit Music Taste",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Update languages, genres & favorite artists",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.5.sp,
                                )
                            }
                            Icon(Icons.Rounded.AutoAwesome, null, tint = LibCyan, modifier = Modifier.size(20.dp))
                        }

                        // Languages
                        TasteSummaryCard(
                            title = "LANGUAGES",
                            items = profile?.favoriteLanguages.orEmpty(),
                            emptyHint = "Not selected yet",
                        )

                        // Genres
                        TasteSummaryCard(
                            title = "FAVORITE GENRES",
                            items = profile?.favoriteGenres.orEmpty(),
                            emptyHint = "Not selected yet",
                        )

                        // Favorite Artists
                        TasteSummaryCard(
                            title = "FAVORITE ARTISTS",
                            items = profile?.favoriteArtists?.map { it.name }.orEmpty(),
                            emptyHint = "No artists picked yet",
                        )

                        // Learned Top Artists from Listening Signals
                        val topLearned = feed?.topArtists.orEmpty()
                        if (topLearned.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(LibCardBg)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "TOP ARTISTS LEARNED FROM YOUR PLAYS",
                                    color = LibMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    topLearned.forEach { a ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(LibElevated)
                                                .border(0.7.dp, LibAccent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                                .padding(horizontal = 11.dp, vertical = 6.dp),
                                        ) {
                                            Text(
                                                text = a.name,
                                                color = LibCyan,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (showEditTaste) {
        MusicTasteOnboardingDialog(
            container = container,
            initialProfile = profile,
            allowDismiss = true,
            onCompleted = { showEditTaste = false },
            onDismiss = { showEditTaste = false },
            onShowMessage = onShowMessage,
        )
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            containerColor = LibCardBg,
            title = { Text("Clear Listening History?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This clears your cloud listening history across Android and Piccio Web.",
                    color = LibMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearHistory = false
                        scope.launch {
                            runCatching { container.musicRepo.clearAllHistory() }
                                .onSuccess { onShowMessage("Listening history cleared") }
                                .onFailure { onShowMessage("Failed: ${it.message}") }
                        }
                    },
                ) {
                    Text("Clear", color = PiccioColors.Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) {
                    Text("Cancel", color = Color.White)
                }
            },
        )
    }

    if (confirmClearDownloads) {
        AlertDialog(
            onDismissRequest = { confirmClearDownloads = false },
            containerColor = LibCardBg,
            title = { Text("Remove All Offline Downloads?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Deletes all locally stored offline audio files on this device to free storage.",
                    color = LibMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearDownloads = false
                        scope.launch {
                            container.musicRepo.clearAllLocalDownloads(clearCloudIndex = false)
                            onShowMessage("Cleared local offline downloads")
                        }
                    },
                ) {
                    Text("Delete Files", color = PiccioColors.Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearDownloads = false }) {
                    Text("Cancel", color = Color.White)
                }
            },
        )
    }
}

@Composable
private fun LibraryEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = LibMuted, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = LibMuted, fontSize = 13.5.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteSummaryCard(
    title: String,
    items: List<String>,
    emptyHint: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LibCardBg)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            color = LibMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
        if (items.isEmpty()) {
            Text(emptyHint, color = LibMuted, fontSize = 13.sp)
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items.forEach { label ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(LibElevated)
                            .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Text(label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryTrackItemRow(
    track: JamTrack,
    subtitle: String,
    isCurrent: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    onPlay: () -> Unit,
    onToggleDownload: (() -> Unit)?,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    trailingTint: Color,
    onTrailingClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) LibAccent.copy(alpha = 0.16f) else LibCardBg)
            .border(
                width = 0.7.dp,
                color = if (isCurrent) LibAccent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.06f),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(LibElevated),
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
                Icon(Icons.Rounded.MusicNote, null, tint = LibAccent, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) LibCyan else Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (downloadProgress != null) "Downloading ${(downloadProgress * 100).toInt()}%..." else subtitle,
                color = if (isDownloaded || downloadProgress != null) LibCyan.copy(alpha = 0.9f) else LibMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onToggleDownload != null) {
            IconButton(onClick = onToggleDownload, modifier = Modifier.size(32.dp)) {
                when {
                    downloadProgress != null -> CircularProgressIndicator(
                        progress = { downloadProgress.coerceIn(0.05f, 1f) },
                        color = LibCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )

                    isDownloaded -> Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Downloaded",
                        tint = LibCyan,
                        modifier = Modifier.size(18.dp),
                    )

                    else -> Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download",
                        tint = LibMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        IconButton(onClick = onTrailingClick, modifier = Modifier.size(32.dp)) {
            Icon(trailingIcon, contentDescription = null, tint = trailingTint, modifier = Modifier.size(19.dp))
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
}
