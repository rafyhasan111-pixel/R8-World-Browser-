package com.example.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.R8Cyan
import kotlinx.coroutines.delay

@Composable
fun IntroVideoOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnFinished by rememberUpdatedState(onFinished)
    val splashBgColor = colorResource(R.color.r8_splash_bg)
    var isMuted by remember { mutableStateOf(false) }
    var firstFrameRendered by remember { mutableStateOf(false) }
    var playbackProgress by remember { mutableFloatStateOf(0f) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(mediaPlayerRef) {
        val player = mediaPlayerRef ?: return@LaunchedEffect
        while (true) {
            val running = runCatching { player.isPlaying }.getOrDefault(false)
            if (running) {
                val duration = runCatching { player.duration }.getOrDefault(0)
                val pos = runCatching { player.currentPosition }.getOrDefault(0)
                if (duration > 0) {
                    playbackProgress = (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                }
            }
            delay(50L)
        }
    }

    LaunchedEffect(isMuted, mediaPlayerRef) {
        val vol = if (isMuted) 0f else 1f
        runCatching { mediaPlayerRef?.setVolume(vol, vol) }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                mediaPlayerRef?.stop()
                mediaPlayerRef?.release()
            }
            mediaPlayerRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(splashBgColor)
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    val textureView = this
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        private var player: MediaPlayer? = null
                        private var surface: Surface? = null
                        private var sourceWidth = 720
                        private var sourceHeight = 1280

                        private fun applyCenterCropTransform(viewWidth: Int, viewHeight: Int) {
                            if (viewWidth <= 0 || viewHeight <= 0 || sourceWidth <= 0 || sourceHeight <= 0) return
                            val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
                            val videoRatio = sourceWidth.toFloat() / sourceHeight.toFloat()
                            val scaleX: Float
                            val scaleY: Float
                            if (videoRatio > viewRatio) {
                                scaleX = videoRatio / viewRatio
                                scaleY = 1f
                            } else {
                                scaleX = 1f
                                scaleY = viewRatio / videoRatio
                            }
                            val matrix = Matrix().apply {
                                setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
                            }
                            textureView.setTransform(matrix)
                        }

                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            val renderSurface = Surface(st)
                            surface = renderSurface
                            applyCenterCropTransform(width, height)

                            try {
                                val uri = Uri.parse("android.resource://${ctx.packageName}/${R.raw.r8_world_intro}")
                                val mp = MediaPlayer().apply {
                                    setDataSource(ctx, uri)
                                    setSurface(renderSurface)
                                    isLooping = false
                                    val vol = if (isMuted) 0f else 1f
                                    setVolume(vol, vol)
                                    setOnVideoSizeChangedListener { _, vw, vh ->
                                        if (vw > 0 && vh > 0) {
                                            sourceWidth = vw
                                            sourceHeight = vh
                                            applyCenterCropTransform(textureView.width, textureView.height)
                                        }
                                    }
                                    setOnPreparedListener { readyPlayer ->
                                        readyPlayer.start()
                                    }
                                    setOnCompletionListener {
                                        playbackProgress = 1f
                                        currentOnFinished()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        currentOnFinished()
                                        true
                                    }
                                    prepareAsync()
                                }
                                player = mp
                                mediaPlayerRef = mp
                            } catch (_: Exception) {
                                currentOnFinished()
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                            applyCenterCropTransform(width, height)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            runCatching {
                                player?.stop()
                                player?.release()
                            }
                            player = null
                            if (mediaPlayerRef != null) mediaPlayerRef = null
                            runCatching { surface?.release() }
                            surface = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                            if (!firstFrameRendered) {
                                textureView.post { firstFrameRendered = true }
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Seamless splash bridge: keep centered R8 emblem over #071426 until Frame 1 paints
        AnimatedVisibility(
            visible = !firstFrameRendered,
            exit = fadeOut(animationSpec = tween(durationMillis = 160)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(splashBgColor),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.img_r8_logo),
                    contentDescription = "R8 World emblem",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(136.dp)
                )
            }
        }

        // Top controls: Mute & Skip (fade in smoothly once video starts)
        AnimatedVisibility(
            visible = firstFrameRendered,
            enter = fadeIn(animationSpec = tween(durationMillis = 320)),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { isMuted = !isMuted },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.45f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("intro_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Unmute intro audio" else "Mute intro audio"
                    )
                }

                FilledTonalButton(
                    onClick = {
                        runCatching { mediaPlayerRef?.stop() }
                        currentOnFinished()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("intro_skip_button")
                ) {
                    Text("Skip", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Skip intro video",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Bottom subtle progress bar
        AnimatedVisibility(
            visible = firstFrameRendered,
            enter = fadeIn(animationSpec = tween(durationMillis = 320)),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinearProgressIndicator(
                    progress = { playbackProgress },
                    color = R8Cyan,
                    trackColor = Color.White.copy(alpha = 0.2f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
                Text(
                    text = "Starting R8 World Browser...",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }
    }
}
