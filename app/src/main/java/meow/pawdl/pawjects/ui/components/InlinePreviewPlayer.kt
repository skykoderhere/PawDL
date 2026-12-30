package meow.pawdl.pawjects.ui.components

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import meow.pawdl.pawjects.engine.StreamSource
import meow.pawdl.pawjects.ui.theme.PawDLIcons
import meow.pawdl.pawjects.ui.theme.PawDLMotion
import meow.pawdl.pawjects.util.UrlUtils

/**
 * Lightweight inline video/audio preview player powered by Media3 ExoPlayer.
 * Streams directly from resolved CDN URLs without writing media files to disk.
 * Automatically pauses on ON_PAUSE/ON_STOP/tab switch and releases on dispose or URL change.
 */
@OptIn(UnstableApi::class)
@Composable
fun InlinePreviewPlayer(
    streamSource: StreamSource,
    thumbnailUrl: String?,
    title: String,
    initialWidth: Int,
    initialHeight: Int,
    autoPlay: Boolean,
    startMuted: Boolean,
    isActiveScreen: Boolean,
    pauseSignal: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isPlaying by remember(streamSource) { mutableStateOf(false) }
    var isBuffering by remember(streamSource) { mutableStateOf(true) }
    var hasFirstFrame by remember(streamSource) { mutableStateOf(false) }
    var isMuted by remember(streamSource, startMuted) { mutableStateOf(startMuted) }
    var playbackError by remember(streamSource) { mutableStateOf(false) }
    var durationMs by remember(streamSource) { mutableLongStateOf(0L) }
    var positionMs by remember(streamSource) { mutableLongStateOf(0L) }
    var isScrubbing by remember(streamSource) { mutableStateOf(false) }
    var showTapFeedback by remember(streamSource) { mutableStateOf(false) }
    var videoWidth by remember(streamSource, initialWidth) { mutableStateOf(initialWidth) }
    var videoHeight by remember(streamSource, initialHeight) { mutableStateOf(initialHeight) }

    val isAudioOnly = streamSource is StreamSource.Progressive && streamSource.isAudioOnly

    val exoPlayer = remember(streamSource) {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(streamSource.headers)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)

        val mediaSource: MediaSource = when (streamSource) {
            is StreamSource.Progressive -> ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(streamSource.videoUrl))
            is StreamSource.AdaptivePair -> {
                val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(streamSource.videoUrl))
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(streamSource.audioUrl))
                MergingMediaSource(videoSource, audioSource)
            }
            is StreamSource.Hls -> HlsMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(streamSource.manifestUrl))
            is StreamSource.Dash -> DashMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(streamSource.manifestUrl))
        }

        ExoPlayer.Builder(context)
            .build()
            .apply {
                volume = if (startMuted) 0f else 1f
                repeatMode = Player.REPEAT_MODE_OFF
                setMediaSource(mediaSource)
                prepare()
                playWhenReady = autoPlay && isActiveScreen
            }
    }

    // Release ExoPlayer strictly when URL changes or composable leaves composition
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    val dur = exoPlayer.duration
                    if (dur > 0L) durationMs = dur
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onRenderedFirstFrame() {
                hasFirstFrame = true
                isBuffering = false
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = true
                isBuffering = false
                isPlaying = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    // Lifecycle hygiene: pause automatically on ON_PAUSE / ON_STOP
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Pause when switching away from Home tab
    LaunchedEffect(isActiveScreen, exoPlayer) {
        if (!isActiveScreen) {
            exoPlayer.pause()
        }
    }

    // Pause when download or share-file job starts
    LaunchedEffect(pauseSignal, exoPlayer) {
        if (pauseSignal > 0) {
            exoPlayer.pause()
        }
    }

    // Update mute volume cleanly
    LaunchedEffect(isMuted, exoPlayer) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    // Poll playback position while playing
    LaunchedEffect(exoPlayer, isPlaying, isScrubbing) {
        while (isPlaying && !isScrubbing) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur > 0L) durationMs = dur
            delay(250L)
        }
    }

    // Auto-hide momentary tap icon feedback
    LaunchedEffect(showTapFeedback) {
        if (showTapFeedback) {
            delay(650L)
            showTapFeedback = false
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.seekTo(0L)
            exoPlayer.play()
        } else if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    if (playbackError) {
        PreviewFallbackBanner(
            thumbnailUrl = thumbnailUrl,
            title = title,
            modifier = modifier
        )
        return
    }

    if (isAudioOnly) {
        AudioPreviewFrame(
            thumbnailUrl = thumbnailUrl,
            title = title,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            isMuted = isMuted,
            positionMs = positionMs,
            durationMs = durationMs,
            onTogglePlay = ::togglePlayPause,
            onToggleMute = { isMuted = !isMuted },
            onSeekChange = { newPos ->
                isScrubbing = true
                positionMs = newPos.toLong()
            },
            onSeekFinished = {
                exoPlayer.seekTo(positionMs)
                isScrubbing = false
            },
            modifier = modifier
        )
        return
    }

    val naturalRatio = if (videoWidth > 0 && videoHeight > 0) {
        (videoWidth.toFloat() / videoHeight.toFloat()).coerceIn(9f / 16f, 16f / 9f)
    } else {
        16f / 9f
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(PawDLMotion.spatialDefault())
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Color.Black)
            .testTag("inline_preview_player"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .aspectRatio(naturalRatio, matchHeightConstraintsFirst = true)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    togglePlayPause()
                    showTapFeedback = true
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Thumbnail poster shown until ExoPlayer renders the first frame
            if (!hasFirstFrame && !thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Loading spinner while buffering
            AnimatedVisibility(
                visible = isBuffering && !showTapFeedback,
                enter = fadeIn(PawDLMotion.effectsFast()),
                exit = fadeOut(PawDLMotion.effectsFast())
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Momentary center Play/Pause tap feedback morph
            AnimatedVisibility(
                visible = showTapFeedback,
                enter = fadeIn(PawDLMotion.effectsFast()) + scaleIn(PawDLMotion.spatialFast(), initialScale = 0.78f),
                exit = fadeOut(PawDLMotion.effectsFast()) + scaleOut(PawDLMotion.spatialFast(), targetScale = 1.15f)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) PawDLIcons.Pause else PawDLIcons.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        // Minimal bottom control strip (no heavy blur)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = ::togglePlayPause,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("preview_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) PawDLIcons.Pause else PawDLIcons.PlayArrow,
                    contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Slider(
                value = if (durationMs > 0L) positionMs.toFloat().coerceIn(0f, durationMs.toFloat()) else 0f,
                onValueChange = { value ->
                    isScrubbing = true
                    positionMs = value.toLong()
                },
                onValueChangeFinished = {
                    exoPlayer.seekTo(positionMs)
                    isScrubbing = false
                },
                valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
                enabled = durationMs > 0L,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .testTag("preview_seek_slider")
            )

            Spacer(Modifier.width(6.dp))

            Text(
                text = formatPreviewClock(positionMs, durationMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = Color.White,
                maxLines = 1
            )

            IconButton(
                onClick = { isMuted = !isMuted },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("preview_mute_button")
            ) {
                Icon(
                    imageVector = if (isMuted) PawDLIcons.VolumeOff else PawDLIcons.VolumeUp,
                    contentDescription = if (isMuted) "Unmute preview" else "Mute preview",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun AudioPreviewFrame(
    thumbnailUrl: String?,
    title: String,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isMuted: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlay: () -> Unit,
    onToggleMute: () -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp)
            .testTag("inline_audio_preview"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center
        ) {
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = PawDLIcons.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            if (isBuffering) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("preview_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) PawDLIcons.Pause else PawDLIcons.PlayArrow,
                        contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Slider(
                    value = if (durationMs > 0L) positionMs.toFloat().coerceIn(0f, durationMs.toFloat()) else 0f,
                    onValueChange = onSeekChange,
                    onValueChangeFinished = onSeekFinished,
                    valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
                    enabled = durationMs > 0L,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("preview_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMuted) PawDLIcons.VolumeOff else PawDLIcons.VolumeUp,
                        contentDescription = if (isMuted) "Unmute" else "Mute",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = formatPreviewClock(positionMs, durationMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}

@Composable
fun PreviewFallbackBanner(
    thumbnailUrl: String?,
    title: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        contentAlignment = Alignment.Center
    ) {
        if (!thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Preview unavailable — you can still download",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatPreviewClock(positionMs: Long, durationMs: Long): String {
    val pos = UrlUtils.formatDuration((positionMs / 1000L).coerceAtLeast(0L)) ?: "0:00"
    val dur = if (durationMs > 0L) {
        UrlUtils.formatDuration((durationMs / 1000L).coerceAtLeast(0L)) ?: "0:00"
    } else {
        "--:--"
    }
    return "$pos / $dur"
}
