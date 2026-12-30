package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ContentTypes
import com.example.data.DownloadQualities
import com.example.data.DownloadQualityOption
import com.example.data.DownloadStatus
import com.example.data.Episode
import com.example.data.MediaContent
import com.example.data.Season
import com.example.data.resolveDownloadOptions
import com.example.ui.components.EmptyCatalogView
import com.example.ui.components.FlixoraGradientButton
import com.example.ui.components.SafePosterImage
import com.example.ui.theme.FlixoraBg
import com.example.ui.theme.FlixoraBorder
import com.example.ui.theme.FlixoraCyan
import com.example.ui.theme.FlixoraCyanLight
import com.example.ui.theme.FlixoraPurple
import com.example.ui.theme.FlixoraScrimBottom
import com.example.ui.theme.FlixoraScrimTop
import com.example.ui.theme.FlixoraSuccess
import com.example.ui.theme.FlixoraSurface
import com.example.ui.theme.FlixoraSurfaceElevated
import com.example.ui.theme.FlixoraTextMuted
import com.example.ui.theme.FlixoraTextPrimary
import com.example.ui.theme.FlixoraTextSecondary
import com.example.viewmodel.ActivePlayback
import com.example.viewmodel.FlixoraViewModel

@Composable
fun ContentDetailScreen(
    content: MediaContent?,
    seasons: List<Season>,
    episodes: List<Episode>,
    viewModel: FlixoraViewModel,
    canManageContent: Boolean = false,
    onBackClick: () -> Unit,
    onPlayStream: (ActivePlayback) -> Unit,
    onAdminManageClick: (MediaContent) -> Unit
) {
    val context = LocalContext.current
    val downloadStates by viewModel.downloadStates.collectAsStateWithLifecycle()

    if (content == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(FlixoraBg).windowInsetsPadding(WindowInsets.statusBars),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                EmptyCatalogView(
                    title = "Content not found",
                    subtitle = "This title is currently unavailable."
                )
                FlixoraGradientButton(text = "Go Back", onClick = onBackClick)
            }
        }
        return
    }

    val isMovie = content.type == ContentTypes.MOVIE
    val contentSeasons = remember(seasons, episodes, content.contentId) {
        val fromSeasonDocs = seasons.filter { it.contentId == content.contentId }.map { it.seasonNumber }
        val fromEpisodeDocs = episodes.filter { it.contentId == content.contentId }.map { it.seasonNumber }
        (fromSeasonDocs + fromEpisodeDocs).distinct().sorted()
    }
    var selectedSeasonNumber by remember(contentSeasons) {
        mutableLongStateOf(contentSeasons.firstOrNull() ?: 1L)
    }
    val seasonEpisodes = remember(episodes, content.contentId, selectedSeasonNumber) {
        episodes.filter { it.contentId == content.contentId && it.seasonNumber == selectedSeasonNumber }
            .sortedBy { it.episodeNumber }
    }
    var pendingDownloadTarget by remember { mutableStateOf<DownloadPickerTarget?>(null) }

    pendingDownloadTarget?.let { target ->
        SelectDownloadQualityDialog(
            title = target.displayTitle,
            options = target.options,
            onSelect = { option ->
                pendingDownloadTarget = null
                viewModel.startDownload(
                    context = context,
                    itemKey = target.itemKey,
                    url = option.url,
                    title = "${target.fileTitle}_${option.quality}"
                )
            },
            onDismiss = { pendingDownloadTarget = null }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FlixoraBg)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        // Large Poster / Banner Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 11f)
                    .background(FlixoraSurfaceElevated)
            ) {
                SafePosterImage(
                    url = content.bannerUrl.ifBlank { content.posterUrl },
                    contentDescription = content.title,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier.fillMaxWidth().height(90.dp).align(Alignment.TopCenter).background(FlixoraScrimTop)
                )
                Box(
                    modifier = Modifier.fillMaxWidth().height(160.dp).align(Alignment.BottomCenter).background(FlixoraScrimBottom)
                )

                // Back & Admin quick actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x88070714))
                            .testTag("detail_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = FlixoraTextPrimary)
                    }
                    if (viewModel.isAdmin || canManageContent) {
                        IconButton(
                            onClick = { onAdminManageClick(content) },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x88070714))
                                .testTag("detail_admin_edit_button")
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Manage title", tint = FlixoraCyanLight)
                        }
                    }
                }

                // Poster Thumbnail + Title overlaid cleanly at bottom
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.5.dp, FlixoraCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    ) {
                        SafePosterImage(
                            url = content.posterUrl,
                            contentDescription = "${content.title} poster",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            color = FlixoraPurple.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.border(0.5.dp, FlixoraCyan.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        ) {
                            Text(
                                text = ContentTypes.displayLabel(content.type).uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                                color = FlixoraCyanLight,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = content.title,
                            style = MaterialTheme.typography.headlineLarge,
                            color = FlixoraTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Metadata Pills Row (Year, Movie Length, Genre, Category)
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item { MetaChip(Icons.Rounded.CalendarMonth, content.releaseYear.toString()) }
                if (content.duration.isNotBlank()) {
                    item { MetaChip(Icons.Rounded.Schedule, content.duration) }
                }
                item { MetaChip(Icons.Rounded.Category, content.category) }
                if (content.genre.isNotBlank()) {
                    item { MetaChip(null, content.genre) }
                }
            }
        }

        // Movie Independent Stream & Download Buttons
        if (isMovie) {
            item {
                val movieDownloadKey = "movie_${content.contentId}"
                val movieDlStatus = downloadStates[movieDownloadKey]
                val movieDownloadOptions = remember(content.downloadUrl, content.downloadLinks) {
                    resolveDownloadOptions(content.downloadUrl, content.downloadLinks)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FlixoraGradientButton(
                        text = "Stream Movie",
                        icon = Icons.Rounded.PlayArrow,
                        enabled = content.streamUrl.isNotBlank(),
                        onClick = {
                            if (content.streamUrl.isNotBlank()) {
                                onPlayStream(
                                    ActivePlayback(
                                        contentId = content.contentId,
                                        title = content.title,
                                        subtitle = "${content.releaseYear} • ${content.duration}",
                                        posterUrl = content.posterUrl,
                                        type = content.type,
                                        streamUrl = content.streamUrl,
                                        downloadUrl = content.downloadUrl,
                                        downloadLinks = content.downloadLinks
                                    )
                                )
                            } else {
                                viewModel.emitMessage("Streaming link not configured for this movie.")
                            }
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "movie_stream_button"
                    )
                    DownloadActionButton(
                        label = "Download",
                        status = movieDlStatus,
                        enabled = movieDownloadOptions.isNotEmpty(),
                        onClick = {
                            pendingDownloadTarget = DownloadPickerTarget(
                                itemKey = movieDownloadKey,
                                displayTitle = content.title,
                                fileTitle = content.title,
                                options = movieDownloadOptions
                            )
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "movie_download_button"
                    )
                }
                if (content.streamUrl.isBlank() || movieDownloadOptions.isEmpty()) {
                    Text(
                        text = "Streaming and download links are not available for this title yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FlixoraTextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Full Synopsis / Description
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = "Storyline",
                    style = MaterialTheme.typography.titleLarge,
                    color = FlixoraTextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = content.description.ifBlank { "No description available for this title yet." },
                    style = MaterialTheme.typography.bodyLarge,
                    color = FlixoraTextSecondary
                )
            }
        }

        // Anime & Web Series Seasons + Individual Episode Stream & Download List
        if (!isMovie) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        text = "Seasons & Episodes",
                        style = MaterialTheme.typography.titleLarge,
                        color = FlixoraTextPrimary
                    )
                    Spacer(Modifier.height(10.dp))
                    if (contentSeasons.isEmpty()) {
                        Surface(
                            color = FlixoraSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, FlixoraBorder, RoundedCornerShape(14.dp))
                        ) {
                            Text(
                                text = "No episodes published yet. Check back soon!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FlixoraTextSecondary,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(contentSeasons) { sNum ->
                                val active = sNum == selectedSeasonNumber
                                Surface(
                                    color = if (active) FlixoraPurple.copy(alpha = 0.28f) else FlixoraSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .border(1.dp, if (active) FlixoraCyan else FlixoraBorder, RoundedCornerShape(12.dp))
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedSeasonNumber = sNum }
                                        .testTag("season_tab_$sNum")
                                ) {
                                    Text(
                                        text = "Season $sNum",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) FlixoraCyanLight else FlixoraTextPrimary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(seasonEpisodes, key = { it.episodeId }) { episode ->
                val epKey = "episode_${episode.episodeId}"
                val epDlStatus = downloadStates[epKey]
                val epDownloadOptions = remember(episode.downloadUrl, episode.downloadLinks) {
                    resolveDownloadOptions(episode.downloadUrl, episode.downloadLinks)
                }
                EpisodeCard(
                    episode = episode,
                    fallbackPoster = content.posterUrl,
                    downloadStatus = epDlStatus,
                    downloadEnabled = epDownloadOptions.isNotEmpty(),
                    onStreamClick = {
                        if (episode.streamUrl.isNotBlank()) {
                            onPlayStream(
                                ActivePlayback(
                                    contentId = content.contentId,
                                    title = content.title,
                                    subtitle = "S${episode.seasonNumber} E${episode.episodeNumber} • ${episode.episodeTitle}",
                                    posterUrl = episode.episodePoster.ifBlank { content.posterUrl },
                                    type = content.type,
                                    streamUrl = episode.streamUrl,
                                    downloadUrl = episode.downloadUrl,
                                    downloadLinks = episode.downloadLinks,
                                    episodeId = episode.episodeId,
                                    episodeLabel = "S${episode.seasonNumber} E${episode.episodeNumber}"
                                )
                            )
                        } else {
                            viewModel.emitMessage("Streaming link not configured for Episode ${episode.episodeNumber}.")
                        }
                    },
                    onDownloadClick = {
                        if (epDownloadOptions.isNotEmpty()) {
                            pendingDownloadTarget = DownloadPickerTarget(
                                itemKey = epKey,
                                displayTitle = "S${episode.seasonNumber} E${episode.episodeNumber} • ${episode.episodeTitle}",
                                fileTitle = "${content.title}_S${episode.seasonNumber}_E${episode.episodeNumber}_${episode.episodeTitle}",
                                options = epDownloadOptions
                            )
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun EpisodeCard(
    episode: Episode,
    fallbackPoster: String,
    downloadStatus: DownloadStatus?,
    downloadEnabled: Boolean,
    onStreamClick: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(FlixoraSurface)
            .border(1.dp, FlixoraBorder, RoundedCornerShape(16.dp))
            .padding(12.dp)
            .testTag("episode_card_${episode.episodeNumber}")
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(FlixoraSurfaceElevated)
            ) {
                SafePosterImage(
                    url = episode.episodePoster.ifBlank { fallbackPoster },
                    contentDescription = episode.episodeTitle,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = Color(0xCC070714),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
                ) {
                    Text(
                        text = "EP ${episode.episodeNumber}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = FlixoraCyanLight,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Episode ${episode.episodeNumber}: ${episode.episodeTitle}",
                    style = MaterialTheme.typography.titleMedium,
                    color = FlixoraTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (episode.duration.isNotBlank()) {
                    Text(
                        text = episode.duration,
                        style = MaterialTheme.typography.bodySmall,
                        color = FlixoraCyanLight
                    )
                }
                if (episode.episodeDescription.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = episode.episodeDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = FlixoraTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Individual Episode Stream & Download Buttons — bound strictly to this episode's own URLs!
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlixoraGradientButton(
                text = "Stream Episode ${episode.episodeNumber}",
                icon = Icons.Rounded.PlayArrow,
                enabled = episode.streamUrl.isNotBlank(),
                onClick = onStreamClick,
                modifier = Modifier.weight(1f).height(48.dp),
                testTag = "stream_episode_${episode.episodeNumber}"
            )
            DownloadActionButton(
                label = "Download Ep ${episode.episodeNumber}",
                status = downloadStatus,
                enabled = downloadEnabled,
                onClick = onDownloadClick,
                modifier = Modifier.weight(1f).height(48.dp),
                testTag = "download_episode_${episode.episodeNumber}"
            )
        }
    }
}

@Composable
private fun DownloadActionButton(
    label: String,
    status: DownloadStatus?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val borderColor = when {
        status?.isCompleted == true -> FlixoraSuccess
        enabled -> FlixoraCyan.copy(alpha = 0.7f)
        else -> FlixoraBorder
    }
    val displayText = when {
        status?.isCompleted == true -> "Downloaded"
        status?.isDownloading == true -> if (status.progressPercent > 0) "${status.progressPercent}%" else "Downloading..."
        else -> label
    }
    Surface(
        color = FlixoraSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .height(50.dp)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled && status?.isDownloading != true, onClick = onClick)
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            when {
                status?.isDownloading == true -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = FlixoraCyanLight,
                        strokeWidth = 2.dp
                    )
                }
                status?.isCompleted == true -> {
                    Icon(Icons.Rounded.CheckCircle, null, tint = FlixoraSuccess, modifier = Modifier.size(18.dp))
                }
                else -> {
                    Icon(
                        Icons.Rounded.Download,
                        null,
                        tint = if (enabled) FlixoraCyanLight else FlixoraTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    status?.isCompleted == true -> FlixoraSuccess
                    enabled -> FlixoraTextPrimary
                    else -> FlixoraTextMuted
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetaChip(icon: ImageVector?, text: String) {
    Surface(
        color = FlixoraSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.border(1.dp, FlixoraBorder, RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = FlixoraCyanLight, modifier = Modifier.size(14.dp))
            }
            Text(text, style = MaterialTheme.typography.labelSmall, color = FlixoraTextPrimary, maxLines = 1)
        }
    }
}

private data class DownloadPickerTarget(
    val itemKey: String,
    val displayTitle: String,
    val fileTitle: String,
    val options: List<DownloadQualityOption>
)

@Composable
internal fun SelectDownloadQualityDialog(
    title: String,
    options: List<DownloadQualityOption>,
    onSelect: (DownloadQualityOption) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FlixoraSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Select Quality",
                    style = MaterialTheme.typography.headlineSmall,
                    color = FlixoraTextPrimary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = FlixoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                options.forEach { option ->
                    val subtitle = when (option.quality) {
                        DownloadQualities.Q360P -> "Data Saver"
                        DownloadQualities.Q480P -> "Standard SD"
                        DownloadQualities.Q720P -> "HD Quality"
                        DownloadQualities.Q1080P -> "Full HD"
                        DownloadQualities.Q4K -> "Ultra HD"
                        else -> "Direct Download"
                    }
                    Surface(
                        color = FlixoraSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, FlixoraBorder, RoundedCornerShape(14.dp))
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(option) }
                            .testTag("download_quality_${option.quality}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = FlixoraPurple.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.border(
                                        0.8.dp,
                                        FlixoraCyan.copy(alpha = 0.6f),
                                        RoundedCornerShape(8.dp)
                                    )
                                ) {
                                    Text(
                                        text = option.quality,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = FlixoraCyanLight,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = FlixoraTextPrimary
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download ${option.quality}",
                                tint = FlixoraCyanLight,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = FlixoraTextSecondary)
            }
        }
    )
}
