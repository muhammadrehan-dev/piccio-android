package com.piccio.app.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.music.JamSessionState
import com.piccio.app.core.music.JamTrack
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.launch

private val JamSheetBg = Color(0xF512151C)
private val JamCardBg = Color(0xFF1A1F28)
private val JamAccent = Color(0xFF0A84FF)
private val JamMuted = Color(0xFF8E95A3)

/**
 * Sleek compact Music Jam bar displayed at the top of ChatScreen when a Jam is live.
 */
@Composable
fun ChatJamBanner(
    jamState: JamSessionState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    onOpenSheet: () -> Unit,
) {
    val track = jamState.track ?: return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF101722))
            .clickable(onClick = onOpenSheet)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1E2634)),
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
                Icon(Icons.Rounded.MusicNote, null, tint = JamAccent, modifier = Modifier.size(20.dp))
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
                text = if (jamState.isBuffering) "Syncing stream..." else "${track.artist} • Jam Live",
                color = Color(0xFF7CEEFF),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onTogglePlay, modifier = Modifier.size(34.dp)) {
            if (jamState.isBuffering) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = JamAccent, strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = if (jamState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (jamState.isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        if (jamState.queue.isNotEmpty()) {
            IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        IconButton(onClick = onStop, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Stop Jam",
                tint = JamMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
    HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.08f))
}

/**
 * Full SimpMusic-style Music Jamming sheet (Search YouTube Music + Now Playing + Synced Queue).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicJamSheet(
    container: AppContainer,
    peerUserId: String?,
    groupId: String?,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val jamState by container.jamEngine.state.collectAsState()
    val scope = rememberCoroutineScope()

    var tabIndex by remember { mutableIntStateOf(if (jamState.active && jamState.track != null) 0 else 1) }
    var searchQuery by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<JamTrack>>(emptyList()) }
    var seekingSlider by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(peerUserId, groupId) {
        container.jamEngine.requestSync(peerUserId, groupId)
    }

    LaunchedEffect(jamState.positionMs, jamState.durationMs, seekingSlider) {
        if (!seekingSlider) {
            val dur = jamState.durationMs.coerceAtLeast(1L)
            sliderValue = (jamState.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }
    }

    fun runSearch(q: String) {
        val trimmed = q.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            searching = true
            runCatching { container.jamEngine.musicService.searchSongs(trimmed) }
                .onSuccess { list ->
                    results = list
                    if (list.isEmpty()) onShowMessage("No songs found for \"$trimmed\"")
                }
                .onFailure { onShowMessage("Search failed: ${it.message}") }
            searching = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = JamSheetBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MusicNote, null, tint = JamAccent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Music Jam",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, "Close", tint = JamMuted)
                }
            }

            // Segmented Tabs: Now Playing | Search
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(JamCardBg)
                    .padding(3.dp),
            ) {
                JamSegmentTab("Now Playing", selected = tabIndex == 0, modifier = Modifier.weight(1f)) {
                    tabIndex = 0
                }
                JamSegmentTab("Search Music", selected = tabIndex == 1, modifier = Modifier.weight(1f)) {
                    tabIndex = 1
                }
            }

            if (tabIndex == 0) {
                val track = jamState.track
                if (!jamState.active || track == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = JamMuted, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("No active music jam", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Search any song to listen together in real time.",
                            color = JamMuted,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(JamAccent)
                                .clickable { tabIndex = 1 }
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                        ) {
                            Text("Browse & Search", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    // Active Track Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(JamCardBg)
                            .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(136.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF232A36)),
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
                                Icon(Icons.Rounded.MusicNote, null, tint = JamAccent, modifier = Modifier.size(48.dp))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = track.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist,
                            color = JamMuted,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!jamState.error.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(jamState.error!!, color = PiccioColors.Danger, fontSize = 12.sp)
                        }

                        Spacer(Modifier.height(10.dp))
                        Slider(
                            value = sliderValue,
                            onValueChange = {
                                seekingSlider = true
                                sliderValue = it
                            },
                            onValueChangeFinished = {
                                seekingSlider = false
                                val targetMs = (sliderValue * jamState.durationMs.coerceAtLeast(1L)).toLong()
                                container.jamEngine.sendControl(peerUserId, groupId, "seek", positionMs = targetMs)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = JamAccent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(formatMs(jamState.positionMs), color = JamMuted, fontSize = 11.5.sp)
                            Text(formatMs(jamState.durationMs), color = JamMuted, fontSize = 11.5.sp)
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    container.jamEngine.sendControl(peerUserId, groupId, "stop")
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(PiccioColors.Danger.copy(alpha = 0.16f)),
                            ) {
                                Icon(Icons.Rounded.Stop, "Stop Jam", tint = PiccioColors.Danger, modifier = Modifier.size(22.dp))
                            }

                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(JamAccent)
                                    .clickable {
                                        val act = if (jamState.isPlaying) "pause" else "play"
                                        container.jamEngine.sendControl(
                                            peerUserId,
                                            groupId,
                                            act,
                                            positionMs = jamState.positionMs,
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (jamState.isBuffering) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = if (jamState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play Pause",
                                        tint = Color.White,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    container.jamEngine.sendControl(peerUserId, groupId, "next")
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.10f)),
                            ) {
                                Icon(Icons.Rounded.SkipNext, "Next Track", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                    }

                    // Up Next Queue
                    if (jamState.queue.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = JamAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "UP NEXT (${jamState.queue.size})",
                                color = JamMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(JamCardBg),
                        ) {
                            items(jamState.queue, key = { "${it.trackId}_${it.title}" }) { qTrack ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = qTrack.title,
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = qTrack.artist,
                                        color = JamMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Search Music Tab
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search songs, artists...", color = JamMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = JamMuted) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { runSearch(searchQuery) }) {
                                Icon(Icons.Rounded.PlayArrow, "Search", tint = JamAccent)
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch(searchQuery) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = JamAccent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(10.dp))

                if (searching) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = JamAccent, strokeWidth = 2.dp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(results, key = { it.trackId }) { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(JamCardBg)
                                    .clickable {
                                        container.voicePlayer.stop()
                                        container.jamEngine.startJam(peerUserId, groupId, track)
                                        tabIndex = 0
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF232A36)),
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
                                        Icon(Icons.Rounded.MusicNote, null, tint = JamAccent)
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = buildString {
                                            append(track.artist)
                                            if (track.durationMs > 0L) append(" • ${formatMs(track.durationMs)}")
                                        },
                                        color = JamMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (jamState.active) {
                                            container.jamEngine.sendControl(
                                                peerUserId,
                                                groupId,
                                                "queue_add",
                                                track = track,
                                            )
                                            onShowMessage("Added \"${track.title}\" to queue")
                                        } else {
                                            container.voicePlayer.stop()
                                            container.jamEngine.startJam(peerUserId, groupId, track)
                                            tabIndex = 0
                                        }
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = if (jamState.active) Icons.Rounded.Add else Icons.Rounded.PlayArrow,
                                        contentDescription = if (jamState.active) "Add to Queue" else "Play Now",
                                        tint = JamAccent,
                                        modifier = Modifier.size(21.dp),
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
private fun JamSegmentTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else JamMuted,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}
