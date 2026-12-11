package space.altavox.ui.components

import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import space.altavox.R

private const val DEFAULT_INTRO_PREPARE_TIMEOUT_MS = 1_800L
private const val MAX_INTRO_WAIT_MS = 9_000L

internal fun shouldAutoBypassStartupVideo(fingerprint: String?): Boolean =
    fingerprint.equals("robolectric", ignoreCase = true)

internal fun resolveStartupIntroTimeoutMs(preparedDurationMs: Int): Long {
    if (preparedDurationMs <= 0) return 6_800L
    return (preparedDurationMs.toLong() + 800L).coerceIn(2_000L, MAX_INTRO_WAIT_MS)
}

@Composable
fun StartupIntroVideoOverlay(
    isSwahili: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnFinished by rememberUpdatedState(onFinished)

    var completed by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var preparedDurationMs by remember { mutableIntStateOf(0) }
    var videoAspectRatio by remember { mutableFloatStateOf(16f / 9f) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    val finishOnce: () -> Unit = remember {
        {
            if (!completed) {
                completed = true
                runCatching { videoViewRef?.stopPlayback() }
                latestOnFinished()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (shouldAutoBypassStartupVideo(Build.FINGERPRINT)) {
            finishOnce()
        }
    }

    LaunchedEffect(isPrepared, preparedDurationMs) {
        if (!isPrepared) {
            delay(DEFAULT_INTRO_PREPARE_TIMEOUT_MS)
            finishOnce()
        } else {
            delay(resolveStartupIntroTimeoutMs(preparedDurationMs))
            finishOnce()
        }
    }

    DisposableEffect(lifecycleOwner, videoViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val view = videoViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching {
                    if (view.isPlaying) view.pause()
                }
                Lifecycle.Event.ON_RESUME -> runCatching {
                    if (!completed && !view.isPlaying) view.start()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    val videoDesc = stringResource(R.string.startup_intro_video_desc)
    val videoUri = remember(context) {
        Uri.parse("android.resource://${context.packageName}/${R.raw.startup_intro}")
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .semantics { contentDescription = videoDesc }
            .testTag("startup_intro_overlay")
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val containerAspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 16f / 9f
            val sizedModifier = if (containerAspect > videoAspectRatio) {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(videoAspectRatio)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(videoAspectRatio)
            }

            AndroidView(
                modifier = sizedModifier.testTag("startup_intro_video_view"),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE)
                        }
                        setOnPreparedListener { mp ->
                            mp.isLooping = false
                            if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                                videoAspectRatio = mp.videoWidth.toFloat() / mp.videoHeight.toFloat()
                            }
                            preparedDurationMs = mp.duration
                            isPrepared = true
                            mp.setOnInfoListener { _, what, _ ->
                                what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START
                            }
                            runCatching { start() }.onFailure { finishOnce() }
                        }
                        setOnCompletionListener {
                            finishOnce()
                        }
                        setOnErrorListener { _, _, _ ->
                            finishOnce()
                            true
                        }
                        setVideoURI(videoUri)
                        videoViewRef = this
                    }
                }
            )
        }

        Surface(
            onClick = finishOnce,
            color = Color(0x99081224),
            contentColor = Color.White,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, Color(0x55FFFFFF)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .safeDrawingPadding()
                .padding(16.dp)
                .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                .testTag("startup_intro_skip_button")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = if (isSwahili) "Ruka" else stringResource(R.string.startup_intro_skip),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }
    }
}
