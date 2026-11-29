package io.github.sammynashed.emran.ui.screens

import android.content.Intent
import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import io.github.sammynashed.emran.data.posts.Post
import io.github.sammynashed.emran.data.posts.PostMedia
import io.github.sammynashed.emran.data.posts.PostMediaKind
import io.github.sammynashed.emran.data.posts.PostsAudioPlayer
import io.github.sammynashed.emran.data.posts.fetchPosts
import io.github.sammynashed.emran.data.posts.readCachedPosts
import io.github.sammynashed.emran.ui.design.GlassButton
import io.github.sammynashed.emran.ui.design.GlassPanel
import io.github.sammynashed.emran.ui.design.LocalSky
import io.github.sammynashed.emran.ui.design.Radius
import io.github.sammynashed.emran.ui.design.ScreenHeader
import io.github.sammynashed.emran.ui.design.Space
import io.github.sammynashed.emran.ui.localization.LocalAppLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Posts page — what Ahmed publishes on the posts site, shown inside the
 * app. Media is inline, the way Maknouni shows it in messages and posts:
 * pictures full-width inside the card (Coil loads them lazily — only
 * visible rows fetch), voice notes with an inline player (play/pause +
 * progress bar), videos with an inline player (tap to play, progress
 * bar). Links of an unknown kind open in the external browser.
 *
 * Works when the site is slow or the phone is offline: the last good
 * list is cached in SharedPreferences (see data/posts/PostsApi.kt) and
 * shown first, then refreshed in the background; pull-to-refresh retries
 * on demand. Loading and error states are plain Arabic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val ar = lang == "ar"
    val sky = LocalSky.current
    val scope = rememberCoroutineScope()

    var posts by remember { mutableStateOf<List<Post>?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf(false) }
    var showingCache by remember { mutableStateOf(false) }
    var audioTick by remember { mutableIntStateOf(0) }

    fun load(refresh: Boolean) {
        scope.launch {
            if (refresh) isRefreshing = true else if (posts == null) isLoading = true
            try {
                val fresh = fetchPosts(context)
                posts = fresh
                loadError = false
                showingCache = false
            } catch (e: Exception) {
                if (posts == null) {
                    loadError = true
                } else {
                    // Keep the list on screen; say plainly it is the saved copy.
                    showingCache = true
                }
            } finally {
                isLoading = false
                isRefreshing = false
            }
        }
    }

    // Cache first: the saved list appears at once, then the network
    // refreshes it quietly in the background.
    LaunchedEffect(Unit) {
        readCachedPosts(context)?.let {
            posts = it
            showingCache = true
        }
        load(refresh = false)
    }

    DisposableEffect(Unit) { onDispose { PostsAudioPlayer.stop() } }

    CompositionLocalProvider(LocalLayoutDirection provides if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(Modifier.fillMaxSize().padding(horizontal = Space.screen)) {
            ScreenHeader(
                title = if (ar) "المنشورات" else "Posts",
                subtitle = when {
                    isLoading -> if (ar) "جارٍ التحميل…" else "Loading…"
                    posts == null -> null
                    ar -> "${posts!!.size} منشور" + if (showingCache) " · نسخة محفوظة" else ""
                    else -> "${posts!!.size} posts" + if (showingCache) " · saved copy" else ""
                },
                onBack = onBack,
            )
            if (showingCache && posts != null) {
                Text(
                    if (ar) "تعذّر التحديث — تُعرض نسخة محفوظة" else "Couldn't refresh — showing a saved copy",
                    color = sky.inkSoft, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { load(refresh = true) },
                state = rememberPullToRefreshState(),
                modifier = Modifier.weight(1f),
            ) {
                when {
                    isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = sky.ink)
                            Spacer(Modifier.height(12.dp))
                            Text(if (ar) "جارٍ تحميل المنشورات…" else "Loading posts…", color = sky.inkSoft, fontSize = 14.sp)
                        }
                    }
                    loadError -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (ar) "تعذّر تحميل المنشورات" else "Couldn't load the posts", color = sky.ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            Text(if (ar) "تأكد من الاتصال بالإنترنت وحاول مجدداً" else "Check your connection and try again", color = sky.inkSoft, fontSize = 13.sp)
                            Spacer(Modifier.height(16.dp))
                            GlassButton(if (ar) "إعادة المحاولة" else "Retry", { loadError = false; load(refresh = true) }, true)
                        }
                    }
                    posts.isNullOrEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (ar) "لا توجد منشورات بعد" else "No posts yet", color = sky.inkSoft, fontSize = 15.sp)
                    }
                    else -> LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 124.dp),
                        verticalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        items(posts!!, key = { it.id }) { post ->
                            PostCard(post, ar, audioTick, onAudioChange = { audioTick++ })
                        }
                    }
                }
            }
        }
    }
}

private fun formatPostDate(raw: String, ar: Boolean): String {
    if (raw.isBlank()) return ""
    val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    val parsed = runCatching {
        Instant.parse(raw).atZone(ZoneId.systemDefault()).toLocalDateTime()
    }.recoverCatching {
        OffsetDateTime.parse(raw).toLocalDateTime()
    }.recoverCatching {
        LocalDateTime.parse(raw)
    }.getOrNull() ?: return raw.take(16)
    val text = parsed.format(formatter)
    if (!ar) return text
    val eastern = mapOf('0' to '٠', '1' to '١', '2' to '٢', '3' to '٣', '4' to '٤', '5' to '٥', '6' to '٦', '7' to '٧', '8' to '٨', '9' to '٩')
    return text.map { eastern[it] ?: it }.joinToString("")
}

private fun mmss(totalSec: Int, ar: Boolean): String {
    val m = (totalSec / 60).coerceAtLeast(0)
    val s = (totalSec % 60).coerceAtLeast(0)
    val text = "$m:${s.toString().padStart(2, '0')}"
    if (!ar) return text
    val eastern = mapOf('0' to '٠', '1' to '١', '2' to '٢', '3' to '٣', '4' to '٤', '5' to '٥', '6' to '٦', '7' to '٧', '8' to '٨', '9' to '٩')
    return text.map { eastern[it] ?: it }.joinToString("")
}

@Composable
private fun PostCard(post: Post, ar: Boolean, audioTick: Int, onAudioChange: () -> Unit) {
    val sky = LocalSky.current
    GlassPanel(Modifier.fillMaxWidth(), cornerRadius = Radius.row, lens = false) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
            if (post.title.isNotBlank()) {
                Text(post.title, color = sky.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
            }
            val date = formatPostDate(post.createdAtRaw, ar)
            if (date.isNotBlank()) {
                Text(date, color = sky.inkSoft, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
            }
            if (post.body.isNotBlank()) {
                Text(post.body, color = sky.ink, fontSize = 15.sp)
            }
            post.media.forEach { media ->
                Spacer(Modifier.height(10.dp))
                when (media.kind) {
                    PostMediaKind.IMAGE -> PostImage(media.url, ar)
                    PostMediaKind.AUDIO -> PostAudio(media.url, ar, audioTick, onAudioChange)
                    PostMediaKind.VIDEO -> PostVideo(media.url, ar)
                    PostMediaKind.LINK -> PostLink(media.url, ar)
                }
            }
        }
    }
}

/** Full-width picture inside the card. Coil loads it only when the row is visible (lazy). */
@Composable
private fun PostImage(url: String, ar: Boolean) {
    AsyncImage(
        model = url,
        contentDescription = if (ar) "صورة المنشور" else "Post image",
        contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 160.dp)
            .clip(RoundedCornerShape(14.dp)),
    )
}

/** Inline voice player: play/pause + seek bar + time, like Maknouni's AudioPlayer. */
@Composable
private fun PostAudio(url: String, ar: Boolean, tick: Int, onAudioChange: () -> Unit) {
    val sky = LocalSky.current
    val isCurrent = PostsAudioPlayer.current == url
    val playing = isCurrent && PostsAudioPlayer.state == "playing"
    val loading = isCurrent && PostsAudioPlayer.state == "loading"
    val error = isCurrent && PostsAudioPlayer.state == "error"
    val positionMs = if (isCurrent) PostsAudioPlayer.positionMs else 0
    val durationMs = if (isCurrent) PostsAudioPlayer.durationMs else 0
    // Recompose while playing so the bar moves (tick is bumped by the poll below).
    tick.let { }
    LaunchedEffect(playing) {
        while (playing) {
            delay(300)
            onAudioChange()
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { PostsAudioPlayer.toggle(url, onAudioChange) }) {
            Icon(
                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null, tint = sky.ink, modifier = Modifier.size(26.dp),
            )
        }
        val durationSec = (durationMs / 1000).coerceAtLeast(0)
        val positionSec = (positionMs / 1000).coerceIn(0, durationSec)
        Slider(
            value = if (durationSec > 0) positionSec.toFloat() / durationSec else 0f,
            onValueChange = { frac -> PostsAudioPlayer.seekTo((frac * durationMs).toInt()) },
            enabled = isCurrent && durationSec > 0,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            when {
                loading -> if (ar) "جارٍ التحميل…" else "Loading…"
                error -> if (ar) "تعذّر التشغيل" else "Couldn't play"
                durationSec > 0 -> "${mmss(positionSec, ar)} / ${mmss(durationSec, ar)}"
                else -> if (ar) "رسالة صوتية" else "Voice message"
            },
            color = sky.inkSoft, fontSize = 12.sp,
        )
    }
}

/** Inline video player (Media3 ExoPlayer, already in the project). Created only on first tap, so a long list costs nothing until a video is played. */
@Composable
private fun PostVideo(url: String, ar: Boolean) {
    val context = LocalContext.current
    val sky = LocalSky.current
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var progressTick by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        onDispose { player?.release() }
    }
    val current = player
    LaunchedEffect(isPlaying, current) {
        while (isPlaying && current != null) {
            delay(300)
            progressTick++
            if (!current.isPlaying) isPlaying = false
        }
    }
    // progressTick only exists to recompose the bar while playing.
    progressTick.let { }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp)).background(Color.Black)
                .clickable {
                    if (current == null) {
                        val p = ExoPlayer.Builder(context).build().apply {
                            addListener(object : Player.Listener {
                                override fun onPlaybackStateChanged(state: Int) {
                                    if (state == Player.STATE_ENDED) isPlaying = false
                                }
                                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                                    failed = true; isPlaying = false
                                }
                            })
                            setMediaItem(MediaItem.fromUri(url))
                            prepare()
                            play()
                        }
                        player = p
                        isPlaying = true
                    } else if (current.isPlaying) {
                        current.pause(); isPlaying = false
                    } else {
                        current.play(); isPlaying = true
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (current != null) {
                AndroidView(
                    factory = { ctx -> TextureView(ctx).also { tv -> attachPostVideo(current, tv) } },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!isPlaying) {
                Box(
                    Modifier.size(56.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
        val durationMs = runCatching { current?.duration ?: 0L }.getOrDefault(0L).coerceAtLeast(0L)
        val positionMs = runCatching { current?.currentPosition ?: 0L }.getOrDefault(0L)
        if (current != null && durationMs > 0) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f),
                    onValueChange = { frac -> current.seekTo((frac * durationMs).toLong()) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${mmss((positionMs / 1000).toInt(), ar)} / ${mmss((durationMs / 1000).toInt(), ar)}",
                    color = sky.inkSoft, fontSize = 12.sp,
                )
            }
        }
        if (failed) {
            Text(if (ar) "تعذّر تشغيل الفيديو" else "Couldn't play the video", color = sky.inkSoft, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** A link the app does not play inline — opens in the external browser, like every tapped link in v2.12. */
@Composable
private fun PostLink(url: String, ar: Boolean) {
    val context = LocalContext.current
    val sky = LocalSky.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(sky.ink.copy(alpha = 0.08f))
            .clickable {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = sky.ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (ar) "فتح الرابط" else "Open link", color = sky.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** Plays [player] into [view] filling it like centre-crop — copied from QuranVideoScreen.attachCropped (TextureView alone would stretch the picture). */
private fun attachPostVideo(player: ExoPlayer, view: TextureView) {
    player.setVideoTextureView(view)
    fun apply(size: VideoSize) {
        val vw = view.width.toFloat(); val vh = view.height.toFloat()
        if (size.width == 0 || size.height == 0 || vw == 0f || vh == 0f) return
        val videoAspect = size.width * size.pixelWidthHeightRatio / size.height
        val viewAspect = vw / vh
        val (sx, sy) = if (videoAspect > viewAspect) (videoAspect / viewAspect) to 1f else 1f to (viewAspect / videoAspect)
        view.setTransform(Matrix().apply { setScale(sx, sy, vw / 2f, vh / 2f) })
    }
    player.addListener(object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) = apply(videoSize)
    })
    view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> apply(player.videoSize) }
}
