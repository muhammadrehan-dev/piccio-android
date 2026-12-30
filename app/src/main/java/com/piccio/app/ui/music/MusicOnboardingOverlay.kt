package com.piccio.app.ui.music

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.music.FavoriteArtistDto
import com.piccio.app.core.music.MusicProfileDto
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.glassSurface
import kotlinx.coroutines.launch

private val ONBOARDING_LANGUAGES = listOf(
    "English",
    "Urdu",
    "Hindi",
    "Punjabi",
    "Arabic",
    "Spanish",
    "Korean",
    "Instrumental",
)

private val ONBOARDING_GENRES = listOf(
    "Pop",
    "Hip-Hop",
    "Pakistani Indie",
    "Bollywood",
    "Punjabi",
    "Lo-Fi",
    "R&B",
    "Phonk",
    "Acoustic",
    "Rock",
    "EDM",
    "Ghazal & Qawwali",
    "Classical",
    "Synthwave",
)

private val CURATED_ARTISTS = listOf(
    FavoriteArtistDto("Arijit Singh"),
    FavoriteArtistDto("Atif Aslam"),
    FavoriteArtistDto("The Weeknd"),
    FavoriteArtistDto("AUR"),
    FavoriteArtistDto("Talha Anjum"),
    FavoriteArtistDto("AP Dhillon"),
    FavoriteArtistDto("Billie Eilish"),
    FavoriteArtistDto("Drake"),
    FavoriteArtistDto("Taylor Swift"),
    FavoriteArtistDto("Indila"),
    FavoriteArtistDto("Nusrat Fateh Ali Khan"),
    FavoriteArtistDto("Hasan Raheem"),
    FavoriteArtistDto("Sidhu Moose Wala"),
    FavoriteArtistDto("Lana Del Rey"),
    FavoriteArtistDto("Travis Scott"),
    FavoriteArtistDto("Karan Aujla"),
    FavoriteArtistDto("Abdul Hannan"),
    FavoriteArtistDto("Coldplay"),
    FavoriteArtistDto("Shreya Ghoshal"),
    FavoriteArtistDto("Eminem"),
    FavoriteArtistDto("Kaifi Khalil"),
)

private val TasteCardBg = Color(0xFF14171D)
private val TasteAccent = PiccioColors.IosBlue
private val TasteCyan = Color(0xFF7CEEFF)
private val TasteMuted = Color(0xFF8E95A3)

/**
 * Spotify-inspired 2-step Music Taste Onboarding & Editor in Piccio's OLED Black & Electric Blue theme:
 * - Step 1: Languages & Music Genres
 * - Step 2: Favorite Artists (curated grid + live InnerTube artist search)
 * Persists to `PUT /api/v1/music/profile` so feed syncs across Android devices & Piccio Web.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicTasteOnboardingDialog(
    container: AppContainer,
    initialProfile: MusicProfileDto?,
    allowDismiss: Boolean,
    onCompleted: () -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }

    val selectedLanguages = remember(initialProfile) {
        mutableStateListOf<String>().apply {
            if (initialProfile != null && initialProfile.favoriteLanguages.isNotEmpty()) {
                addAll(initialProfile.favoriteLanguages)
            }
        }
    }
    val selectedGenres = remember(initialProfile) {
        mutableStateListOf<String>().apply {
            if (initialProfile != null && initialProfile.favoriteGenres.isNotEmpty()) {
                addAll(initialProfile.favoriteGenres)
            }
        }
    }
    val selectedArtists = remember(initialProfile) {
        mutableStateListOf<FavoriteArtistDto>().apply {
            if (initialProfile != null && initialProfile.favoriteArtists.isNotEmpty()) {
                addAll(initialProfile.favoriteArtists)
            }
        }
    }

    var artistQuery by remember { mutableStateOf("") }
    var searchingArtists by remember { mutableStateOf(false) }
    var discoveredArtists by remember { mutableStateOf<List<FavoriteArtistDto>>(emptyList()) }

    val allArtistOptions = remember(discoveredArtists, selectedArtists.size) {
        (selectedArtists + discoveredArtists + CURATED_ARTISTS)
            .filter { it.name.isNotBlank() }
            .distinctBy { it.name.trim().lowercase() }
    }

    fun searchForArtists(q: String) {
        val trimmed = q.trim()
        if (trimmed.isEmpty()) {
            discoveredArtists = emptyList()
            return
        }
        scope.launch {
            searchingArtists = true
            val found = runCatching {
                container.musicService.searchSongs(trimmed, 16)
                    .mapNotNull { t ->
                        val name = t.artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
                        if (name.length < 2 || name.equals("Unknown Artist", true)) null
                        else FavoriteArtistDto(name = name, artworkUrl = t.artworkUrl)
                    }
                    .distinctBy { it.name.lowercase() }
            }.getOrDefault(emptyList())
            discoveredArtists = if (found.isEmpty()) {
                listOf(FavoriteArtistDto(name = trimmed))
            } else {
                listOf(FavoriteArtistDto(name = trimmed, artworkUrl = found.firstOrNull()?.artworkUrl)) + found
            }.distinctBy { it.name.lowercase() }
            searchingArtists = false
        }
    }

    fun toggleArtist(artist: FavoriteArtistDto) {
        val key = artist.name.trim().lowercase()
        val idx = selectedArtists.indexOfFirst { it.name.trim().lowercase() == key }
        if (idx >= 0) {
            selectedArtists.removeAt(idx)
        } else {
            selectedArtists.add(artist)
        }
    }

    fun finishOnboarding() {
        scope.launch {
            saving = true
            val langs = if (selectedLanguages.isEmpty()) listOf("English") else selectedLanguages.toList()
            val genres = if (selectedGenres.isEmpty()) listOf("Pop") else selectedGenres.toList()
            val enrichedArtists = selectedArtists.map { a ->
                val art = a.artworkUrl?.takeIf { it.isNotBlank() }
                    ?: container.musicService.getCachedArtistArtwork(a.name)
                if (!art.isNullOrBlank()) a.copy(artworkUrl = art) else a
            }
            runCatching {
                container.musicRepo.saveProfile(
                    genres = genres,
                    languages = langs,
                    artists = enrichedArtists,
                )
            }.onSuccess {
                onShowMessage("Your music taste is saved & synced")
                onCompleted()
            }.onFailure { err ->
                onShowMessage("Could not save taste profile: ${err.message}")
            }
            saving = false
        }
    }

    Dialog(
        onDismissRequest = { if (allowDismiss && !saving) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = allowDismiss && !saving,
            dismissOnClickOutside = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF040B18), Color(0xFF000000), Color(0xFF000000)),
                    ),
                )
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (step == 1) {
                    IconButton(onClick = { step = 0 }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = TasteCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "PERSONALIZE FEED",
                            color = TasteAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                    }
                }

                // Step indicator pills
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(if (step == 0) 24.dp else 8.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (step == 0) TasteAccent else Color.White.copy(alpha = 0.22f)),
                    )
                    Box(
                        modifier = Modifier
                            .width(if (step == 1) 24.dp else 8.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (step == 1) TasteAccent else Color.White.copy(alpha = 0.22f)),
                    )
                }

                if (allowDismiss) {
                    IconButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, "Close", tint = TasteMuted)
                    }
                } else {
                    Spacer(Modifier.size(36.dp))
                }
            }

            if (step == 0) {
                // Step 1: Languages & Genres
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "What music do you vibe with?",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Pick your languages and genres. Your personalized feed syncs automatically across phones and Piccio Web.",
                        color = TasteMuted,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    )

                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = "LANGUAGES",
                        color = TasteMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ONBOARDING_LANGUAGES.forEach { lang ->
                            val selected = lang in selectedLanguages
                            TasteChoiceChip(
                                label = lang,
                                selected = selected,
                                onClick = {
                                    if (selected) selectedLanguages.remove(lang)
                                    else selectedLanguages.add(lang)
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = "GENRES & MOODS (${selectedGenres.size} selected)",
                        color = TasteMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        ONBOARDING_GENRES.forEach { genre ->
                            val selected = genre in selectedGenres
                            TasteChoiceChip(
                                label = genre,
                                selected = selected,
                                onClick = {
                                    if (selected) selectedGenres.remove(genre)
                                    else selectedGenres.add(genre)
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }

                // Bottom Continue Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    val canContinue = selectedGenres.isNotEmpty() || selectedLanguages.isNotEmpty()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .background(if (canContinue) TasteAccent else Color(0xFF1F2633))
                            .clickable(enabled = canContinue) { step = 1 },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (canContinue) "Next: Pick Artists" else "Select at least 1 genre",
                            color = if (canContinue) Color.White else TasteMuted,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else {
                // Step 2: Artists Picker + Search
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = "Choose 3 or more artists",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "We use this to build your Daily Mixes, Quick Picks, and Discover Weekly.",
                        color = TasteMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )

                    Spacer(Modifier.height(12.dp))
                    // Search any artist
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .glassSurface(
                                shape = RoundedCornerShape(14.dp),
                                fillColor = PiccioColors.GlassFillLight,
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = TasteMuted, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (artistQuery.isEmpty()) {
                                Text("Search any artist...", color = TasteMuted, fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = artistQuery,
                                onValueChange = { artistQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                                cursorBrush = SolidColor(TasteAccent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { searchForArtists(artistQuery) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (searchingArtists) {
                            CircularProgressIndicator(
                                color = TasteAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else if (artistQuery.isNotBlank()) {
                            Text(
                                text = "Find",
                                color = TasteCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { searchForArtists(artistQuery) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = TasteMuted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        artistQuery = ""
                                        discoveredArtists = emptyList()
                                    },
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(allArtistOptions, key = { it.name.trim().lowercase() }) { artist ->
                            val isSelected = selectedArtists.any {
                                it.name.trim().equals(artist.name.trim(), ignoreCase = true)
                            }
                            ArtistBubbleItem(
                                artist = artist,
                                musicService = container.musicService,
                                selected = isSelected,
                                onClick = { toggleArtist(artist) },
                            )
                        }
                    }
                }

                // Bottom Save Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    val ready = selectedArtists.isNotEmpty() && !saving
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .background(if (ready) TasteAccent else Color(0xFF1F2633))
                            .clickable(enabled = ready) { finishOnboarding() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (saving) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Text(
                                text = when {
                                    selectedArtists.size >= 3 -> "Build My Feed (${selectedArtists.size} artists)"
                                    selectedArtists.isNotEmpty() -> "Continue (${selectedArtists.size}/3 recommended)"
                                    else -> "Pick at least 1 artist"
                                },
                                color = if (ready) Color.White else TasteMuted,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasteChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) TasteAccent.copy(alpha = 0.25f) else TasteCardBg)
            .border(
                width = if (selected) 1.1.dp else 0.7.dp,
                color = if (selected) TasteAccent else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = TasteCyan,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = label,
            color = if (selected) Color.White else Color(0xFFD0D6E0),
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun ArtistBubbleItem(
    artist: FavoriteArtistDto,
    musicService: com.piccio.app.core.music.InnerTubeMusicService,
    selected: Boolean,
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
            .fillMaxWidth()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(84.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            Brush.linearGradient(listOf(Color(0xFF0A84FF), Color(0xFF0A7D8F)))
                        } else {
                            Brush.linearGradient(listOf(Color(0xFF1D2433), Color(0xFF121620)))
                        },
                    )
                    .border(
                        width = if (selected) 2.2.dp else 0.8.dp,
                        color = if (selected) TasteCyan else Color.White.copy(alpha = 0.12f),
                        shape = CircleShape,
                    ),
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
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = if (selected) Color.White else TasteAccent,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = initials,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(TasteAccent)
                        .border(1.5.dp, Color.Black, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = artist.name,
            color = if (selected) TasteCyan else Color.White,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 15.sp,
        )
    }
}
