package com.bloodtv.tv

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BgCanvas = Color(0xFF0B0C10)
private val BgPanel = Color(0xFF12151E)
private val BgCard = Color(0xFF181C28)
private val BgCardFocused = Color(0xFF251A22)
private val Crimson = Color(0xFFDC2626)
private val CrimsonSoft = Color(0x33DC2626)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextMuted = Color(0xFF94A3B8)
private val BorderSubtle = Color(0xFF232838)

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            BloodTvTheme {
                BloodTvApp(onLanguageChanged = ::recreate)
            }
        }
    }
}

@Composable
private fun BloodTvTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Crimson,
        onPrimary = Color.White,
        background = BgCanvas,
        surface = BgPanel,
        onBackground = TextPrimary,
        onSurface = TextPrimary,
    )
    MaterialTheme(colorScheme = scheme) {
        if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
            // Otherwise a Latin channel name would sit at the left of its mirrored row
            ProvideTextStyle(TextStyle(textAlign = TextAlign.Right), content)
        } else {
            content()
        }
    }
}

/** Addresses, logins and JSON read left to right in every language. */
@Composable
private fun codeStyle(): TextStyle =
    LocalTextStyle.current.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left)

@Composable
private fun BloodTvApp(onLanguageChanged: () -> Unit, vm: BloodTvViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val screens = rememberSaveableStateHolder()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas)
    ) {
        val playing = state.activeChannel
        if (playing != null) {
            BackHandler { vm.closePlayer() }
            PlayerScreen(
                channel = playing,
                epgEntry = state.epg.entries[playing.epgKey()],
                isFavorite = playing.url in state.favorites,
                initialResumeMs = if (playing.isVod) state.resumePositionsMs[playing.url] ?: 0L else 0L,
                onSaveResume = { posMs, durMs ->
                    if (playing.isVod) vm.saveResumePosition(playing.url, posMs, durMs)
                },
                onBack = { vm.closePlayer() },
                onToggleFavorite = { vm.toggleFavorite(playing.url) },
                onZapPrev = { vm.zapChannel(-1) },
                onZapNext = { vm.zapChannel(1) },
            )
        } else {
            // The player replaces this screen, which would otherwise come back scrolled to the top
            screens.SaveableStateProvider("browse") {
                BrowseScreen(state = state, vm = vm)
            }
        }

        if (state.showAddDialog) {
            AddSourceDialog(
                onDismiss = { vm.openAddDialog(false) },
                onAddM3u = { name, url, epg -> vm.addM3uSource(name, url, epg) },
                onAddXtream = { name, server, user, pass ->
                    vm.addXtreamSource(name, server, user, pass)
                },
            )
        }

        if (state.showEpgDialog) {
            EpgUrlDialog(
                initialUrl = state.epgUrl,
                onDismiss = { vm.openEpgDialog(false) },
                onSubmit = { vm.loadEpg(it) },
            )
        }

        if (state.showSyncDialog) {
            SyncBackupDialog(
                onDismiss = { vm.openSyncDialog(false) },
                onSyncLan = { vm.syncFromLanUrl(it) },
                onImportJson = { vm.importBackupJson(it) },
                onExportBackup = { vm.exportBackupToFile() },
            )
        }

        if (state.showLanguageDialog) {
            LanguageDialog(onDismiss = { vm.openLanguageDialog(false) }, onChanged = onLanguageChanged)
        }
    }
}

/**
 * Gives focus back to the row that opened the player or a series once its list is shown again, so a
 * remote carries on from there; touch has no focus to keep. [opened] holds that row's key; the row clears it when it takes focus.
 */
@Composable
private fun Modifier.returnFocus(key: String, opened: MutableState<String?>): Modifier {
    val requester = remember { FocusRequester() }
    val input = LocalInputModeManager.current
    LaunchedEffect(Unit) {
        if (opened.value == key) {
            opened.value = null
            if (input.inputMode != InputMode.Touch) requester.requestFocus()
        }
    }
    return focusRequester(requester)
}

@Composable
private fun BrowseScreen(state: BloodTvUiState, vm: BloodTvViewModel) {
    var showMenu by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val uiMode = LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK
        val compact = maxWidth < 840.dp && uiMode != Configuration.UI_MODE_TYPE_TELEVISION
        BackHandler(enabled = compact && showMenu) { showMenu = false }
        Row(Modifier.fillMaxSize().then(if (compact) Modifier.safeDrawingPadding() else Modifier)) {
            // Compact screens show one pane at a time.
            if (!compact || showMenu) {
                Column(
                    modifier = Modifier
                        .then(if (compact) Modifier.fillMaxWidth() else Modifier.width(268.dp))
                        .fillMaxHeight()
                        .background(BgPanel)
                        .padding(horizontal = 16.dp, vertical = 20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 18.dp, start = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Crimson)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = words(R.string.app_name),
                            color = TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (compact) {
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { showMenu = false }) {
                                Icon(Icons.Default.Close, words(R.string.back), tint = TextPrimary)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "v0.1.0",
                            color = TextMuted,
                            fontSize = 12.sp,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) {
                        TvActionButton(
                            label = words(R.string.add_source),
                            accent = true,
                            modifier = Modifier.weight(1f),
                            onClick = { vm.openAddDialog(true) },
                        )
                        TvActionButton(
                            label = words(R.string.epg),
                            accent = false,
                            modifier = Modifier.weight(0.75f),
                            onClick = { vm.openEpgDialog(true) },
                        )
                    }
                    TvActionButton(
                        label = words(R.string.sync_from_mac),
                        accent = false,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        onClick = { vm.openSyncDialog(true) },
                    )

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        item {
                            SidebarItem(
                                label = words(R.string.all_channels),
                                badge = "${state.channels.size}",
                                selected = state.section == NavSection.ALL,
                                onClick = { vm.selectSection(NavSection.ALL); showMenu = false },
                            )
                        }
                        item {
                            SidebarItem(
                                label = words(R.string.favorites),
                                badge = "${state.favorites.size}",
                                selected = state.section == NavSection.FAVORITES,
                                onClick = { vm.selectSection(NavSection.FAVORITES); showMenu = false },
                            )
                        }
                        val vodCount = state.channels.count { it.isVod }
                        if (vodCount > 0) {
                            item {
                                SidebarItem(
                                    label = words(R.string.movies),
                                    badge = "$vodCount",
                                    selected = state.section == NavSection.VOD,
                                    onClick = { vm.selectSection(NavSection.VOD); showMenu = false },
                                )
                            }
                        }
                        if (state.series.isNotEmpty()) {
                            item {
                                SidebarItem(
                                    label = words(R.string.series),
                                    badge = "${state.series.size}",
                                    selected = state.section == NavSection.SERIES,
                                    onClick = { vm.selectSection(NavSection.SERIES); showMenu = false },
                                )
                            }
                        }
                        item {
                            SidebarItem(
                                label = words(R.string.tv_guide),
                                badge = if (state.epg.totalPrograms > 0) "${state.epg.totalPrograms}" else "",
                                selected = state.section == NavSection.TV_GUIDE,
                                onClick = { vm.selectSection(NavSection.TV_GUIDE); showMenu = false },
                            )
                        }

                        item {
                            SidebarItem(
                                label = words(R.string.language),
                                badge = AppLanguage.current(LocalContext.current).label,
                                selected = false,
                                onClick = { vm.openLanguageDialog(true) },
                            )
                        }

                        if (state.sources.isNotEmpty()) {
                            item {
                                SectionHeading(words(R.string.playlists))
                            }
                            itemsIndexed(state.sources) { idx, src ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    SidebarItem(
                                        label = src.name,
                                        badge = if (src.isXtream) "XT" else "M3U",
                                        selected = idx == state.activeSourceIndex,
                                        modifier = Modifier.weight(1f),
                                        onClick = { vm.loadSource(idx); showMenu = false },
                                    )
                                    IconButton(
                                        onClick = { vm.removeSource(idx) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = words(R.string.remove_playlist),
                                            tint = TextMuted,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (state.groups.isNotEmpty()) {
                            item {
                                SectionHeading(words(R.string.groups))
                            }
                            items(state.groups) { g ->
                                SidebarItem(
                                    label = groupLabel(g.name),
                                    badge = "${g.count}",
                                    selected = state.section == NavSection.GROUP && state.selectedGroup == g.name,
                                    onClick = { vm.selectSection(NavSection.GROUP, g.name); showMenu = false },
                                )
                            }
                        }
                    }

                    Text(
                        text = state.status.say(LocalContext.current),
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 10.dp, start = 4.dp)
                    )
                }

            }
            if (!compact || !showMenu) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = if (compact) 12.dp else 24.dp, vertical = 16.dp)
                ) {
                    // Top Header + Fuzzy Search Bar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                    ) {
                        if (compact) {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.Menu, words(R.string.playlists), tint = TextPrimary)
                            }
                        }
                        val heading = when (state.section) {
                            NavSection.ALL -> words(R.string.all_channels)
                            NavSection.FAVORITES -> words(R.string.favorites)
                            NavSection.VOD -> words(R.string.movies)
                            NavSection.SERIES -> state.activeSeries?.name?.ifBlank { null } ?: words(R.string.series)
                            NavSection.TV_GUIDE -> words(R.string.tv_guide)
                            NavSection.GROUP -> if (state.selectedGroup.isEmpty()) words(R.string.group) else groupLabel(state.selectedGroup)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = heading,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = TextPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = words(R.string.channels_shown, state.visibleIndices.size),
                                color = TextMuted,
                                fontSize = 12.sp,
                            )
                        }

                        if (!compact) BrowseControls(state, vm, compact)
                    }
                    if (compact) {
                        BrowseControls(state, vm, compact)
                        Spacer(Modifier.height(12.dp))
                    }

                    if (state.loading) {
                        LinearProgressIndicator(
                            color = Crimson,
                            trackColor = BgCard,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                        )
                    }

                    if (state.section == NavSection.TV_GUIDE) {
                        TvGuideTimeline(state = state, onPlay = { vm.playChannel(it) })
                    } else if (state.section == NavSection.SERIES) {
                        SeriesBrowser(state = state, vm = vm)
                    } else {
                        ChannelList(
                            state = state,
                            onPlay = { vm.playChannel(it) },
                            onToggleFav = { vm.toggleFavorite(it.url) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseControls(state: BloodTvUiState, vm: BloodTvViewModel, compact: Boolean) {
    if (state.section == NavSection.TV_GUIDE) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvActionButton(words(R.string.hours_back), false, onClick = { vm.shiftGuideHours(-2) })
            TvActionButton(words(R.string.now), true, onClick = { vm.shiftGuideHours(0) })
            TvActionButton(words(R.string.hours_ahead), false, onClick = { vm.shiftGuideHours(2) })
        }
    } else {
        OutlinedTextField(
            value = state.query,
            onValueChange = { vm.updateQuery(it) },
            placeholder = { Text(words(R.string.search_channels), color = TextMuted) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Crimson,
                unfocusedBorderColor = BorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = BgCard,
                unfocusedContainerColor = BgCard,
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = if (compact) Modifier.fillMaxWidth() else Modifier.width(300.dp)
        )
    }
}

@Composable
private fun ChannelList(
    state: BloodTvUiState,
    onPlay: (Channel) -> Unit,
    onToggleFav: (Channel) -> Unit,
) {
    if (state.visibleIndices.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(words(R.string.no_match), color = TextMuted, fontSize = 16.sp)
        }
        return
    }

    val opened = rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(state.visibleIndices, key = { idx -> "${idx}_${state.channels[idx].url}" }) { idx ->
            val ch = state.channels[idx]
            val key = "${idx}_${ch.url}"
            val epgEntry = state.epg.entries[ch.epgKey()]
            val isFav = ch.url in state.favorites
            ChannelRow(
                channel = ch,
                nowNext = epgEntry?.nowNext,
                isFavorite = isFav,
                resumeMs = if (ch.isVod) state.resumePositionsMs[ch.url] ?: 0L else 0L,
                modifier = Modifier.returnFocus(key, opened),
                onClick = {
                    opened.value = key
                    onPlay(ch)
                },
                onToggleFav = { onToggleFav(ch) },
            )
        }
    }
}

@Composable
private fun ChannelRow(
    channel: Channel,
    nowNext: NowNext?,
    isFavorite: Boolean,
    resumeMs: Long = 0L,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) BgCardFocused else BgCard
    val border = if (focused) Crimson else BorderSubtle

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, border, RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Channel Logo / Initials Badge
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1F2433))
        ) {
            if (channel.logo.isNotBlank()) {
                AsyncImage(
                    model = channel.logo,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                )
            } else {
                Text(
                    text = channel.name.take(2).uppercase(),
                    color = Crimson,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = channel.name,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (channel.isVod) {
                    Spacer(Modifier.width(8.dp))
                    val vodLabel = if (resumeMs >= 5_000L) words(R.string.resume_at, formatMmSs(resumeMs)) else "VOD"
                    val vodBg = if (resumeMs >= 5_000L) Color(0xFF10B981) else Crimson
                    Text(
                        text = vodLabel,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(vodBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            val nowProg = nowNext?.now
            if (nowProg != null) {
                Text(
                    text = nowNext.next?.let { words(R.string.now_and_next, nowProg.title, it.title) }
                        ?: words(R.string.now_playing, nowProg.title),
                    color = TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
                LinearProgressIndicator(
                    progress = { nowNext.progress.coerceIn(0f, 1f) },
                    color = Crimson,
                    trackColor = BorderSubtle,
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(3.dp)
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            } else {
                Text(
                    text = groupLabel(channel.group),
                    color = TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(onClick = onToggleFav) {
            Icon(
                imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = words(R.string.favorite),
                tint = if (isFavorite) Color(0xFFFBBF24) else TextMuted,
            )
        }
    }
}

@Composable
private fun SeriesBrowser(state: BloodTvUiState, vm: BloodTvViewModel) {
    val active = state.activeSeries
    // Held here because opening a series takes the list off the screen
    val seriesListState = rememberLazyListState()
    val openedSeries = rememberSaveable { mutableStateOf<String?>(null) }
    if (active != null) {
        BackHandler { vm.closeSeries() }
        val openedEpisode = rememberSaveable { mutableStateOf<String?>(null) }
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                TvActionButton(words(R.string.back), false, onClick = { vm.closeSeries() })
                if (active.seasons.isNotEmpty()) {
                    for (sNum in active.seasons.take(12)) {
                        TvActionButton(
                            label = words(R.string.season, sNum),
                            accent = state.activeSeason == sNum,
                            onClick = { vm.selectSeason(sNum) },
                        )
                    }
                }
            }
            if (state.loadingSeriesInfo) {
                LinearProgressIndicator(
                    color = Crimson,
                    trackColor = BgCard,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                )
            }
            val eps = active.episodes.filter { active.seasons.isEmpty() || it.season == state.activeSeason }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(eps, key = { "${it.season}_${it.id}" }) { ep ->
                    val key = "${ep.season}_${ep.id}"
                    val resumeMs = state.resumePositionsMs[ep.url] ?: 0L
                    var focused by remember { mutableStateOf(false) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .returnFocus(key, openedEpisode)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (focused) BgCardFocused else BgCard)
                            .border(if (focused) 2.dp else 1.dp, if (focused) Crimson else BorderSubtle, RoundedCornerShape(12.dp))
                            .onFocusChanged { focused = it.isFocused }
                            .focusable()
                            .clickable {
                                openedEpisode.value = key
                                vm.playEpisode(ep, active.name)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = words(R.string.episode, ep.episodeNum, ep.title),
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (ep.plot.isNotBlank()) {
                                Text(
                                    text = ep.plot,
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (resumeMs >= 5_000L) {
                            Text(
                                text = words(R.string.resume_at, formatMmSs(resumeMs)),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF10B981))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val q = state.query.trim().lowercase()
    val filtered = if (q.isEmpty()) state.series else state.series.filter {
        it.name.lowercase().contains(q) || it.group.lowercase().contains(q)
    }
    if (filtered.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(words(R.string.no_series), color = TextMuted, fontSize = 16.sp)
        }
        return
    }
    LazyColumn(
        state = seriesListState,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(filtered, key = { it.seriesId }) { s ->
            var focused by remember { mutableStateOf(false) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .returnFocus(s.seriesId, openedSeries)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (focused) BgCardFocused else BgCard)
                    .border(if (focused) 2.dp else 1.dp, if (focused) Crimson else BorderSubtle, RoundedCornerShape(12.dp))
                    .onFocusChanged { focused = it.isFocused }
                    .focusable()
                    .clickable {
                        openedSeries.value = s.seriesId
                        vm.openSeries(s)
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.name,
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = groupLabel(s.group) + (if (s.rating.isNotBlank()) " · ★ ${s.rating}" else ""),
                        color = TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun formatMmSs(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    val mm = m.toString().padStart(2, '0')
    val ss = s.toString().padStart(2, '0')
    return if (h > 0) "$h:$mm:$ss" else "$mm:$ss"
}

@Composable
private fun TvGuideTimeline(state: BloodTvUiState, onPlay: (Channel) -> Unit) {
    val nowSec = System.currentTimeMillis() / 1000L
    val baseStart = (nowSec - (nowSec % 1800L)) + state.guideOffsetHours * 3600L
    val windowSecs = 3 * 3600L
    val baseEnd = baseStart + windowSecs
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.ROOT) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Time Ruler
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 200.dp, bottom = 8.dp)
        ) {
            for (slot in 0..5) {
                val ts = baseStart + slot * 1800L
                Text(
                    text = fmt.format(Date(ts * 1000L)),
                    color = TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val opened = rememberSaveable { mutableStateOf<String?>(null) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.channels.take(120), key = { it.url + it.name }) { ch ->
                val key = ch.url + ch.name
                val progs = state.epg.entries[ch.epgKey()]?.window?.filter {
                    it.stop > baseStart && it.start < baseEnd
                }.orEmpty()

                var focused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .returnFocus(key, opened)
                        .fillMaxWidth()
                        .height(58.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (focused) BgCardFocused else BgCard)
                        .border(if (focused) 2.dp else 1.dp, if (focused) Crimson else BorderSubtle, RoundedCornerShape(10.dp))
                        .onFocusChanged { focused = it.isFocused }
                        .focusable()
                        .clickable {
                            opened.value = key
                            onPlay(ch)
                        }
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = ch.name,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(188.dp).padding(end = 10.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp)
                    ) {
                        if (progs.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF141824))
                                    .padding(horizontal = 10.dp)
                            ) {
                                Text(words(R.string.no_schedule), color = TextMuted, fontSize = 12.sp)
                            }
                        } else {
                            for (p in progs) {
                                val clippedStart = maxOf(p.start, baseStart)
                                val clippedStop = minOf(p.stop, baseEnd)
                                val weight = ((clippedStop - clippedStart).toFloat() / windowSecs.toFloat()).coerceAtLeast(0.08f)
                                val isLive = p.start <= nowSec && nowSec < p.stop
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .weight(weight)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isLive) CrimsonSoft else Color(0xFF1F2433))
                                        .border(1.dp, if (isLive) Crimson else BorderSubtle, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = p.title,
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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

@OptIn(UnstableApi::class)
@Composable
private fun PlayerScreen(
    channel: Channel,
    epgEntry: EpgEntry?,
    isFavorite: Boolean,
    initialResumeMs: Long = 0L,
    onSaveResume: (Long, Long) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onZapPrev: () -> Unit,
    onZapNext: () -> Unit,
) {
    val context = LocalContext.current
    var showOsd by remember { mutableStateOf(true) }
    var osdNonce by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var audioTracks by remember { mutableStateOf<List<Pair<String, TrackSelectionOverride>>>(emptyList()) }
    var subtitleTracks by remember { mutableStateOf<List<Pair<String, TrackSelectionOverride?>>>(emptyList()) }
    var audioIndex by remember { mutableIntStateOf(0) }
    var subIndex by remember { mutableIntStateOf(0) }

    val exoPlayer = remember(channel.url, reloadNonce) {
        val headers = mutableMapOf<String, String>()
        if (channel.referrer.isNotBlank()) headers["Referer"] = channel.referrer
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(channel.userAgent.ifBlank { "BloodTV/0.8.0 (Android TV)" })
            .setDefaultRequestProperties(headers)
        val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(channel.url))
                if (channel.isVod && initialResumeMs >= 5_000L) {
                    seekTo(initialResumeMs)
                }
                playWhenReady = true
                prepare()
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.errorCodeName + (error.message?.let { ": $it" } ?: "")
                showOsd = true
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audios = mutableListOf<Pair<String, TrackSelectionOverride>>()
                val subs = mutableListOf<Pair<String, TrackSelectionOverride?>>(context.words(R.string.off) to null)
                for (group in tracks.groups) {
                    if (group.type == C.TRACK_TYPE_AUDIO) {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val label = fmt.label ?: fmt.language?.uppercase() ?: context.words(R.string.audio_track, audios.size + 1)
                            audios += label to TrackSelectionOverride(group.mediaTrackGroup, i)
                        }
                    } else if (group.type == C.TRACK_TYPE_TEXT) {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val label = fmt.label ?: fmt.language?.uppercase() ?: context.words(R.string.subtitle_track, subs.size)
                            subs += label to TrackSelectionOverride(group.mediaTrackGroup, i)
                        }
                    }
                }
                audioTracks = audios
                subtitleTracks = subs
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            if (channel.isVod) {
                onSaveResume(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, channel.url, channel.isVod) {
        if (channel.isVod) {
            while (true) {
                delay(5000L)
                val pos = exoPlayer.currentPosition
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                if (pos >= 5_000L) {
                    onSaveResume(pos, dur)
                }
            }
        }
    }

    LaunchedEffect(showOsd, osdNonce, isPlaying, playbackError) {
        if (showOsd && isPlaying && playbackError == null) {
            delay(4500L)
            showOsd = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    showOsd = true
                    osdNonce++
                    when (ev.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_CHANNEL_UP -> { onZapNext(); true }
                        KeyEvent.KEYCODE_CHANNEL_DOWN -> { onZapPrev(); true }
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .clickable {
                showOsd = !showOsd
                osdNonce++
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            update = { view -> view.player = exoPlayer },
            modifier = Modifier.fillMaxSize()
        )

        if (showOsd) {
            // Top Gradient + Channel & EPG Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xDD000000), Color.Transparent))
                    )
                    .padding(horizontal = 28.dp, vertical = 22.dp)
            ) {
                TvActionButton(words(R.string.back_to_guide), false, onClick = onBack)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channel.name,
                        color = TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    val now = epgEntry?.nowNext?.now
                    Text(
                        text = if (now != null) words(R.string.live_now, now.title) else groupLabel(channel.group),
                        color = TextMuted,
                        fontSize = 13.sp,
                    )
                }
                TvActionButton(
                    label = words(if (isFavorite) R.string.favorited else R.string.add_favorite),
                    accent = isFavorite,
                    onClick = onToggleFavorite,
                )
            }

            if (playbackError != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xDD12151E))
                        .border(1.dp, Crimson, RoundedCornerShape(14.dp))
                        .padding(24.dp)
                ) {
                    Text(words(R.string.stream_error), color = Crimson, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(playbackError ?: "", color = TextMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    TvActionButton(words(R.string.retry_stream), true, onClick = {
                        playbackError = null
                        reloadNonce++
                    })
                }
            }

            // Bottom Control Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .horizontalScroll(rememberScrollState())
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE000000)))
                    )
                    .padding(horizontal = 28.dp, vertical = 22.dp)
            ) {
                TvActionButton(
                    label = words(if (isPlaying) R.string.pause else R.string.play),
                    accent = true,
                    onClick = {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        osdNonce++
                    },
                )
                TvActionButton(words(R.string.previous_channel), false, onClick = onZapPrev)
                TvActionButton(words(R.string.next_channel), false, onClick = onZapNext)
                TvActionButton(words(R.string.retry), false, onClick = {
                    playbackError = null
                    reloadNonce++
                })

                Spacer(Modifier.weight(1f))

                if (audioTracks.size > 1) {
                    val label = audioTracks.getOrNull(audioIndex)?.first ?: words(R.string.audio)
                    TvActionButton(words(R.string.audio_is, label), false, onClick = {
                        audioIndex = (audioIndex + 1) % audioTracks.size
                        val ov = audioTracks[audioIndex].second
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setOverrideForType(ov)
                            .build()
                        osdNonce++
                    })
                }
                if (subtitleTracks.size > 1) {
                    val label = subtitleTracks.getOrNull(subIndex)?.first ?: words(R.string.off)
                    TvActionButton(words(R.string.subtitles_are, label), false, onClick = {
                        subIndex = (subIndex + 1) % subtitleTracks.size
                        val ov = subtitleTracks[subIndex].second
                        val b = exoPlayer.trackSelectionParameters.buildUpon()
                        if (ov == null) {
                            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        } else {
                            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            b.setOverrideForType(ov)
                        }
                        exoPlayer.trackSelectionParameters = b.build()
                        osdNonce++
                    })
                }
            }
        }
    }
}

@Composable
private fun SidebarItem(
    label: String,
    badge: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> BgCardFocused
        selected -> CrimsonSoft
        else -> Color.Transparent
    }
    val borderColor = when {
        focused -> Crimson
        selected -> Color(0x66DC2626)
        else -> Color.Transparent
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            color = if (selected || focused) TextPrimary else TextMuted,
            fontSize = 14.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (badge.isNotEmpty()) {
            Text(
                text = badge,
                color = if (selected) Crimson else TextMuted,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        text = title,
        color = TextMuted,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        // Spacing would pull joined Arabic letters apart
        letterSpacing = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 0.sp else 1.sp,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 8.dp)
    )
}

@Composable
private fun TvActionButton(
    label: String,
    accent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (accent) Crimson else BgCard,
            contentColor = TextPrimary,
        ),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Color.White else BorderSubtle),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun AddSourceDialog(
    onDismiss: () -> Unit,
    onAddM3u: (String, String, String) -> Unit,
    onAddXtream: (String, String, String, String) -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) } // 0 = M3U, 1 = Xtream
    var name by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    var xtServer by remember { mutableStateOf("") }
    var xtUser by remember { mutableStateOf("") }
    var xtPass by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgPanel,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = { Text(words(R.string.add_source_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.width(420.dp).verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvActionButton(words(R.string.m3u_url), tab == 0, Modifier.weight(1f)) { tab = 0 }
                    TvActionButton("Xtream Codes", tab == 1, Modifier.weight(1f)) { tab = 1 }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(words(R.string.playlist_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (tab == 0) {
                    OutlinedTextField(
                        value = m3uUrl,
                        onValueChange = { m3uUrl = it },
                        textStyle = codeStyle(),
                        label = { Text(words(R.string.m3u_url)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = epgUrl,
                        onValueChange = { epgUrl = it },
                        textStyle = codeStyle(),
                        label = { Text(words(R.string.epg_url)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = xtServer,
                        onValueChange = { xtServer = it },
                        textStyle = codeStyle(),
                        label = { Text(words(R.string.server_url)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = xtUser,
                        onValueChange = { xtUser = it },
                        textStyle = codeStyle(),
                        label = { Text(words(R.string.username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = xtPass,
                        onValueChange = { xtPass = it },
                        textStyle = codeStyle(),
                        label = { Text(words(R.string.password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            DialogButtons {
                TvActionButton(words(R.string.cancel), false, onClick = onDismiss)
                TvActionButton(words(R.string.add_and_load), true) {
                    if (tab == 0) {
                        onAddM3u(name, m3uUrl, epgUrl)
                    } else {
                        onAddXtream(name, xtServer, xtUser, xtPass)
                    }
                }
            }
        }
    )
}

@Composable
private fun SyncBackupDialog(
    onDismiss: () -> Unit,
    onSyncLan: (String) -> Unit,
    onImportJson: (String) -> Unit,
    onExportBackup: () -> String,
) {
    var modeLan by remember { mutableStateOf(true) }
    var lanUrl by remember { mutableStateOf("") }
    var jsonText by remember { mutableStateOf("") }
    val context = LocalContext.current
    var exportMsg by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(BgPanel)
                .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = words(R.string.sync_title),
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvActionButton(words(R.string.lan_sync), modeLan, onClick = { modeLan = true })
                TvActionButton(words(R.string.json_backup), !modeLan, onClick = { modeLan = false })
            }
            if (modeLan) {
                Text(
                    text = words(R.string.sync_help),
                    color = TextMuted,
                    fontSize = 12.sp,
                )
                OutlinedTextField(
                    value = lanUrl,
                    onValueChange = { lanUrl = it },
                    textStyle = codeStyle(),
                    placeholder = { Text(SYNC_ADDRESS_EXAMPLE, color = TextMuted, style = codeStyle()) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Crimson,
                        unfocusedBorderColor = BorderSubtle,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = BgCard,
                        unfocusedContainerColor = BgCard,
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TvActionButton(words(R.string.cancel), false, onClick = onDismiss)
                    Spacer(Modifier.width(10.dp))
                    TvActionButton(words(R.string.pull_from_mac), true, onClick = { onSyncLan(lanUrl) })
                }
            } else {
                Text(
                    text = words(R.string.backup_help),
                    color = TextMuted,
                    fontSize = 12.sp,
                )
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { jsonText = it },
                    textStyle = codeStyle(),
                    placeholder = { Text("{\"version\":1,\"playlists\":[...]}", color = TextMuted, style = codeStyle()) },
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Crimson,
                        unfocusedBorderColor = BorderSubtle,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = BgCard,
                        unfocusedContainerColor = BgCard,
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (exportMsg.isNotEmpty()) {
                    Text(exportMsg, color = Color(0xFF10B981), fontSize = 11.sp)
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TvActionButton(words(R.string.export_json), false, onClick = {
                        exportMsg = context.words(R.string.saved_to, onExportBackup())
                    })
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvActionButton(words(R.string.cancel), false, onClick = onDismiss)
                        TvActionButton(words(R.string.import_json), true, onClick = { onImportJson(jsonText) })
                    }
                }
            }
        }
    }
}

@Composable
private fun EpgUrlDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgPanel,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = { Text(words(R.string.epg_title), fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                textStyle = codeStyle(),
                label = { Text(words(R.string.epg_feed_url)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            DialogButtons {
                TvActionButton(words(R.string.cancel), false, onClick = onDismiss)
                TvActionButton(words(R.string.load_epg), true) { onSubmit(url) }
            }
        }
    )
}

/** A dialog's buttons in our own row: `dismissButton` loses the gap between them in Arabic. */
@Composable
private fun DialogButtons(buttons: @Composable RowScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = buttons)
}

@Composable
private fun LanguageDialog(onDismiss: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val chosen = AppLanguage.chosen(context)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgPanel,
        titleContentColor = TextPrimary,
        title = { Text(words(R.string.language), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.width(320.dp)) {
                for (language in listOf(null) + AppLanguage.entries) {
                    TvActionButton(
                        label = language?.label ?: words(R.string.system_language, AppLanguage.system().label),
                        accent = language == chosen,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            AppLanguage.choose(context, language)
                            onDismiss()
                            onChanged()
                        },
                    )
                }
            }
        },
        confirmButton = {
            TvActionButton(words(R.string.cancel), false, onClick = onDismiss)
        },
    )
}
