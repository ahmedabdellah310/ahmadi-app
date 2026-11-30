package io.github.sammynashed.emran.ui.screens

import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.github.sammynashed.emran.data.posts.Post
import io.github.sammynashed.emran.data.posts.PostMedia
import io.github.sammynashed.emran.data.posts.PostMediaKind
import io.github.sammynashed.emran.data.posts.PostsAudioPlayer
import io.github.sammynashed.emran.data.posts.PostsConfig
import io.github.sammynashed.emran.data.posts.PostsEngageApi
import io.github.sammynashed.emran.data.posts.PostsEngageApi.PostComment
import io.github.sammynashed.emran.data.posts.PostsUnread
import io.github.sammynashed.emran.data.posts.fetchPosts
import io.github.sammynashed.emran.data.posts.readCachedPosts
import io.github.sammynashed.emran.data.update.ForcedUpdate
import io.github.sammynashed.emran.ui.design.GlassButton
import io.github.sammynashed.emran.ui.design.GlassPanel
import io.github.sammynashed.emran.ui.design.LocalSky
import io.github.sammynashed.emran.ui.design.Radius
import io.github.sammynashed.emran.ui.design.ScreenHeader
import io.github.sammynashed.emran.ui.design.Space
import io.github.sammynashed.emran.ui.localization.LocalAppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The gold of the «جديد» pill (FineTuneScreen) — the liked heart and the «مثبّت» badge use it. */
private val EngageGold = Color(0xFFC9A227)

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

    // ---- Engagement (likes / comments / share) ----
    // The anonymous device id (a UUID stored once in SharedPreferences).
    val deviceId = remember { PostsEngageApi.getDeviceId(context) }
    // Posts this device liked (one Supabase query for the whole list).
    var likedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Taps in flight, so a double-tap cannot race the toggle.
    var likeBusyIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Optimistic count bumps, applied the moment a tap lands so the number
    // moves at once. They are cleared on every successful fetch, because
    // the fresh server counts are authoritative and already include the
    // tap by then (the like/comment call finished before the fetch).
    var likeDelta by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var commentDelta by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    // The post whose comments sheet is open, or null.
    var commentsPost by remember { mutableStateOf<Post?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun toggleLike(post: Post) {
        val id = post.id
        if (id in likeBusyIds) return
        val wasLiked = id in likedIds
        likedIds = if (wasLiked) likedIds - id else likedIds + id
        likeDelta = likeDelta + (id to ((likeDelta[id] ?: 0) + if (wasLiked) -1 else 1))
        likeBusyIds = likeBusyIds + id
        scope.launch {
            try {
                if (wasLiked) PostsEngageApi.unlikePost(id, deviceId)
                else PostsEngageApi.likePost(id, deviceId)
            } catch (e: Exception) {
                // The network call failed: revert the optimistic tap, so
                // the heart and the count go back to the true state.
                likedIds = if (wasLiked) likedIds + id else likedIds - id
                likeDelta = likeDelta + (id to ((likeDelta[id] ?: 0) + if (wasLiked) 1 else -1))
            } finally {
                likeBusyIds = likeBusyIds - id
            }
        }
    }

    fun sharePost(post: Post) {
        scope.launch {
            // The latest-version link is fetched LIVE at share time, never
            // hardcoded; a failed fetch falls back to the updates site.
            val apkUrl = PostsEngageApi.fetchLatestApkUrl()
            val postLink = "${PostsConfig.POSTS_SITE_URL}/#post-${post.id}"
            val appLine = if (apkUrl != null) {
                if (ar) "حمّل تطبيق الأحمدي — آخر إصدار: $apkUrl"
                else "Get Alahmady — latest version: $apkUrl"
            } else {
                if (ar) "حمّل تطبيق الأحمدي: ${ForcedUpdate.BASE_URL}"
                else "Get Alahmady: ${ForcedUpdate.BASE_URL}"
            }
            val text = buildString {
                if (post.title.isNotBlank()) appendLine(post.title)
                appendLine(postLink)
                append(appLine)
            }
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            runCatching {
                context.startActivity(
                    Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun load(refresh: Boolean) {
        scope.launch {
            if (refresh) isRefreshing = true else if (posts == null) isLoading = true
            try {
                val fresh = fetchPosts(context)
                posts = fresh
                loadError = false
                showingCache = false
                // Fresh server counts are authoritative: drop the
                // optimistic bumps, and re-read which posts this device
                // liked (one query for the whole list).
                likeDelta = emptyMap()
                commentDelta = emptyMap()
                runCatching {
                    likedIds = PostsEngageApi.fetchLikedPostIds(deviceId, fresh.map { it.id })
                }
                // The page is open, so everything on it is now read: the
                // «جديد» badge in Settings clears.
                PostsUnread.markSeen(context, fresh.firstOrNull()?.id)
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
        PostsUnread.ensureLoaded(context)
        readCachedPosts(context)?.let {
            posts = it
            showingCache = true
        }
        load(refresh = false)
    }

    // Live without refresh: a quiet re-fetch every 15 s merges new posts
    // in. The list is keyed by post id, so the scroll position never
    // resets when a row is added or changed; no exit/re-enter needed.
    //
    // ONLY while RESUMED: a plain LaunchedEffect keeps running when the
    // app is backgrounded — Home / lock screen keeps the composition, so
    // this loop kept fetching and calling markSeen() from the background.
    // Every new post was marked seen within 15 s of arriving, before the
    // worker ever saw it, so no new-post notification (and no «جديد»
    // badge) ever appeared. repeatOnLifecycle suspends the loop the
    // moment the screen stops being resumed.
    val postsSnapshot by rememberUpdatedState(posts)
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(15_000)
                runCatching { fetchPosts(context) }.onSuccess { fresh ->
                    if (fresh != postsSnapshot) posts = fresh
                    // Fresh server counts are authoritative (see load()).
                    likeDelta = emptyMap()
                    commentDelta = emptyMap()
                    PostsUnread.markSeen(context, fresh.firstOrNull()?.id)
                }
            }
        }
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
                            PostCard(
                                post = post,
                                ar = ar,
                                audioTick = audioTick,
                                onAudioChange = { audioTick++ },
                                liked = post.id in likedIds,
                                likeCount = (post.likeCount + (likeDelta[post.id] ?: 0)).coerceAtLeast(0),
                                commentCount = (post.commentCount + (commentDelta[post.id] ?: 0)).coerceAtLeast(0),
                                onLikeClick = { toggleLike(post) },
                                onCommentsClick = { commentsPost = post },
                                onShareClick = { sharePost(post) },
                            )
                        }
                    }
                }
            }
        }
        // ---- Comments sheet: the same ModalBottomSheet pattern as the
        // long-press sheet in HelpChatScreen. ----
        commentsPost?.let { target ->
            ModalBottomSheet(
                onDismissRequest = { commentsPost = null },
                sheetState = sheetState,
            ) {
                CommentsSheet(
                    post = target,
                    ar = ar,
                    deviceId = deviceId,
                    onCommentPosted = {
                        commentDelta = commentDelta + (target.id to ((commentDelta[target.id] ?: 0) + 1))
                    },
                )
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

/** A count in Eastern Arabic numerals when the UI is Arabic (like the dates above). */
private fun formatCount(count: Int, ar: Boolean): String {
    val text = count.toString()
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
private fun PostCard(
    post: Post,
    ar: Boolean,
    audioTick: Int,
    onAudioChange: () -> Unit,
    liked: Boolean,
    likeCount: Int,
    commentCount: Int,
    onLikeClick: () -> Unit,
    onCommentsClick: () -> Unit,
    onShareClick: () -> Unit,
) {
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
            // Engagement row: like (heart + count), comments (count, opens
            // the sheet), share. SVG line icons only, no emoji.
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                EngagementButton(
                    icon = if (liked) Icons.Filled.Favorite else Icons.Outlined.Favorite,
                    label = formatCount(likeCount, ar),
                    tint = if (liked) EngageGold else sky.inkSoft,
                    contentDescription = if (ar) "إعجاب" else "Like",
                    onClick = onLikeClick,
                )
                Spacer(Modifier.width(8.dp))
                EngagementButton(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = formatCount(commentCount, ar),
                    tint = sky.inkSoft,
                    contentDescription = if (ar) "التعليقات" else "Comments",
                    onClick = onCommentsClick,
                )
                Spacer(Modifier.weight(1f))
                EngagementButton(
                    icon = Icons.Outlined.Share,
                    label = null,
                    tint = sky.inkSoft,
                    contentDescription = if (ar) "مشاركة" else "Share",
                    onClick = onShareClick,
                )
            }
        }
    }
}

/** One engagement action: an SVG line icon and an optional count. */
@Composable
private fun EngagementButton(
    icon: ImageVector,
    label: String?,
    tint: Color,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(22.dp))
        if (label != null) {
            Spacer(Modifier.width(6.dp))
            Text(label, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** Full-width picture inside the card. Coil loads it only when the row is visible (lazy).
 * A tap opens it full-screen with pinch zoom (up to 5x, panning while zoomed). */
@Composable
private fun PostImage(url: String, ar: Boolean) {
    var fullscreen by remember { mutableStateOf(false) }
    AsyncImage(
        model = url,
        contentDescription = if (ar) "صورة المنشور" else "Post image",
        contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 160.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { fullscreen = true },
    )
    if (fullscreen) {
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                var scale by remember { mutableFloatStateOf(1f) }
                var offset by remember { mutableStateOf(Offset.Zero) }
                AsyncImage(
                    model = url,
                    contentDescription = if (ar) "صورة المنشور" else "Post image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val next = (scale * zoom).coerceIn(1f, 5f)
                                scale = next
                                offset = if (next <= 1f) Offset.Zero else offset + pan
                            }
                        },
                )
                IconButton(
                    onClick = { fullscreen = false },
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = if (ar) "إغلاق" else "Close", tint = Color.White)
                }
            }
        }
    }
}

/** Inline voice player: play/pause + seek bar + time, like Maknouni's AudioPlayer. */
@Composable
private fun PostAudio(url: String, ar: Boolean, tick: Int, onAudioChange: () -> Unit) {
    val context = LocalContext.current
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
        // Maknouni's AudioPlayer has a download button on the row: the
        // system's DownloadManager saves it to Downloads and shows its
        // own progress + completion, so the app needs no storage permission.
        IconButton(onClick = { downloadPostMedia(context, url, ar) }) {
            Icon(
                Icons.Filled.Download,
                contentDescription = if (ar) "تنزيل" else "Download",
                tint = sky.inkSoft, modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Saves a post's audio (or any media URL) to Downloads via DownloadManager. */
private fun downloadPostMedia(context: android.content.Context, url: String, ar: Boolean) {
    val fileName = url.substringBefore('?').substringBefore('#').substringAfterLast('/').takeIf { it.isNotBlank() }
        ?: if (ar) "صوت-الأحمدي.mp3" else "alahmady-audio.mp3"
    val request = DownloadManager.Request(Uri.parse(url))
        .setTitle(fileName)
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(false)
    runCatching {
        (context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
    }
}

/** The UA both the video stream and the download fallback use: some CDNs/edge filters stall or
 * challenge the default ExoPlayer UA, leaving the player buffering forever. */
private const val POST_VIDEO_UA = "Mozilla/5.0 (Linux; Android 14; Moto G35 5G) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

/** Inline video player (Media3 ExoPlayer + PlayerView, the standard
 * rendering path: PlayerView owns its SurfaceView, so frames show
 * reliably where the hand-rolled TextureView stayed black on some
 * phones). Created only on first tap, so a long list costs nothing
 * until a video is played.
 *
 * v2.6.2 — stream first, download-then-play on failure: the v2.6.1 streaming fix (browser UA
 * + cross-protocol redirects) still left the player on «تعذّر تشغيل الفيديو» on Ahmed's phone,
 * while the same file plays in Chrome on the same phone and the file/host are proven healthy
 * (faststart moov, clean ffmpeg decode, Cloudinary answers 206) — the streaming path itself
 * fails on that network. So on ANY stream error or a 15 s stall, the player downloads the
 * whole file with OkHttp (browser UA, resume from a partial file) into the app cache, showing
 * a «جارٍ تحميل الفيديو… ٪» progress indicator, then plays the local file with the same
 * ExoPlayer. There is NO browser exit any more: «فتح في المتصفح» is gone for good; if the
 * download itself fails, only a retry button shows (it resumes the download).
 *
 * The look and behaviour follow Maknouni's VideoPlayer: a rounded black
 * container, a big blue circular centre play button with a glow, an
 * overlay (seek bar + mono current/total time + player label +
 * fullscreen) that hides itself while playing, and a tap that plays /
 * pauses and brings the controls back. */
@Composable
private fun PostVideo(url: String, ar: Boolean) {
    val context = LocalContext.current
    val sky = LocalSky.current
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var progressTick by remember { mutableIntStateOf(0) }
    // Download fallback (v2.6.2): the whole file, fetched with OkHttp and played from cache.
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadFailed by remember { mutableStateOf(false) }
    var downloadAttempted by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var showControls by remember { mutableStateOf(true) }
    var fullscreen by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        onDispose { downloadJob?.cancel(); player?.release() }
    }
    val current = player

    /** The cached copy of this video (one file per URL, in the app cache). */
    fun downloadFile(): File {
        val dir = File(context.cacheDir, "post-videos").apply { mkdirs() }
        return File(dir, "video-${kotlin.math.abs(url.hashCode())}.mp4")
    }

    /** Switches the existing player to the downloaded file and plays it. */
    fun playLocalFile(file: File) {
        val p = player ?: return
        p.stop()
        p.clearMediaItems()
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        p.prepare()
        p.play()
        isPlaying = true
        isLoading = true
        showControls = true
    }

    /**
     * Downloads the whole video with OkHttp (browser UA, follows redirects, resumes a partial
     * file with a Range request) and plays it from the cache. A 416 means the cached file is
     * already complete, so it plays at once; a 200 to a Range request means the server ignored
     * the range, so the file is fetched from zero.
     */
    fun startDownload() {
        if (downloading) return
        downloadAttempted = true
        downloadFailed = false
        downloading = true
        downloadProgress = 0f
        isLoading = false
        isPlaying = false
        downloadJob = scope.launch(Dispatchers.IO) {
            val file = downloadFile()
            try {
                val client = OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .build()
                val existing = if (file.exists()) file.length() else 0L
                val requestBuilder = Request.Builder().url(url)
                    .header("User-Agent", POST_VIDEO_UA)
                if (existing > 0) requestBuilder.header("Range", "bytes=$existing-")
                val response = client.newCall(requestBuilder.build()).execute()
                response.use { resp ->
                    if (!resp.isSuccessful && resp.code != 416) throw IOException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IOException("empty body")
                    if (resp.code == 416) {
                        // The cached file is already complete: play it.
                        withContext(Dispatchers.Main) {
                            if (!downloading) return@withContext
                            downloading = false
                            downloadProgress = 1f
                            playLocalFile(file)
                        }
                        return@launch
                    }
                    val append = resp.code == 206 && existing > 0
                    val total = (if (append) existing else 0L) + body.contentLength().coerceAtLeast(0L)
                    var downloaded = if (append) existing else 0L
                    FileOutputStream(file, append).use { out ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    val frac = (downloaded.toFloat() / total).coerceIn(0f, 1f)
                                    withContext(Dispatchers.Main) { downloadProgress = frac }
                                }
                            }
                        }
                    }
                    if (file.length() == 0L) throw IOException("empty file")
                    withContext(Dispatchers.Main) {
                        if (!downloading) return@withContext // the stream recovered meanwhile
                        downloading = false
                        downloadProgress = 1f
                        playLocalFile(file)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e // the stream recovered and cancelled the download: not a failure
            } catch (e: Exception) {
                android.util.Log.w("PostVideo", "download failed for $url", e)
                withContext(Dispatchers.Main) {
                    downloading = false
                    downloadFailed = true
                    isLoading = false
                    isPlaying = false
                }
            }
        }
    }

    LaunchedEffect(isPlaying, current) {
        while (isPlaying && current != null) {
            delay(300)
            progressTick++
            if (!current.isPlaying) isPlaying = false
        }
    }
    // progressTick only exists to recompose the bar while playing.
    progressTick.let { }
    // Auto-hide the overlay while playing, Maknouni-style (1.5 s after
    // play starts or after any tap); pausing always brings it back.
    LaunchedEffect(isPlaying, showControls) {
        if (isPlaying && showControls) {
            delay(1_500)
            showControls = false
        }
    }
    // Never spin forever: if the player is still buffering 15 s after
    // the tap, fall back to downloading the file instead of failing.
    LaunchedEffect(isLoading, current) {
        if (isLoading && current != null) {
            delay(15_000)
            if (isLoading) {
                if (!downloadAttempted) {
                    startDownload()
                } else if (!downloading) {
                    // The local file is stalling too: show retry, stop spinning.
                    downloadFailed = true
                    isLoading = false
                }
            }
        }
    }
    fun togglePlay() {
        if (downloading) return // a tap during the download does nothing
        val p = current
        when {
            p == null -> {
                downloadFailed = false
                downloadAttempted = false
                // Browser-like User-Agent: some CDNs/edge filters stall or
                // challenge the default ExoPlayer UA, leaving the player
                // buffering forever. Redirects stay allowed.
                val dataSourceFactory = DefaultHttpDataSource.Factory()
                    .setUserAgent(POST_VIDEO_UA)
                    .setAllowCrossProtocolRedirects(true)
                val created = ExoPlayer.Builder(context)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                    .build().apply {
                    addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(state: Int) {
                            if (state == Player.STATE_BUFFERING) isLoading = true
                            if (state == Player.STATE_READY) {
                                isLoading = false
                                downloadFailed = false
                                // The stream recovered: the fallback download is no longer needed.
                                if (downloading) {
                                    downloadJob?.cancel()
                                    downloadJob = null
                                    downloading = false
                                }
                            }
                            if (state == Player.STATE_ENDED) { isPlaying = false; isLoading = false }
                        }
                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            if (downloading) return // the download fallback is already running
                            // Streaming failed: download the file and play it locally.
                            // Only if the download was already tried does this mean real failure.
                            if (!downloadAttempted) {
                                startDownload()
                            } else {
                                downloadFailed = true
                                isPlaying = false
                                isLoading = false
                            }
                        }
                    })
                    setMediaItem(
                        MediaItem.Builder().setUri(url)
                            .setMimeType(MimeTypes.VIDEO_MP4).build()
                    )
                    prepare()
                    play()
                }
                player = created
                isPlaying = true
                isLoading = true
                showControls = true
            }
            p.isPlaying -> { p.pause(); isPlaying = false; showControls = true }
            else -> { p.play(); isPlaying = true; showControls = true }
        }
    }
    val durationMs = runCatching { current?.duration ?: 0L }.getOrDefault(0L).coerceAtLeast(0L)
    val positionMs = runCatching { current?.currentPosition ?: 0L }.getOrDefault(0L)
    fun playerViewFactory(ctx: android.content.Context) = PlayerView(ctx).apply {
        this.player = current
        useController = false
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        isClickable = false
    }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp)).background(Color.Black)
                .clickable { togglePlay() },
            contentAlignment = Alignment.Center,
        ) {
            // One PlayerView owns the player at a time: the inline one
            // steps aside while the fullscreen dialog shows, and
            // re-attaches (update block) when the dialog closes.
            if (current != null && !fullscreen) {
                AndroidView(
                    factory = ::playerViewFactory,
                    update = { it.player = current },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            VideoOverlay(
                isPlaying = isPlaying, isLoading = isLoading, showControls = showControls,
                positionMs = positionMs, durationMs = durationMs, ar = ar,
                hasPlayer = current != null,
                onTogglePlay = { togglePlay() },
                onSeek = { frac -> current?.seekTo((frac * durationMs).toLong()) },
                onFullscreen = { fullscreen = true },
            )
            if (downloading) {
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (ar) "جارٍ تحميل الفيديو… ${formatCount((downloadProgress * 100).toInt(), ar)}٪"
                        else "Downloading video… ${(downloadProgress * 100).toInt()}%",
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF3B82F6),
                        trackColor = Color.White.copy(alpha = 0.25f),
                    )
                }
            }
        }
        if (fullscreen && current != null) {
            Dialog(
                onDismissRequest = { fullscreen = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black)
                        .clickable { togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    AndroidView(
                        factory = ::playerViewFactory,
                        update = { it.player = current },
                        modifier = Modifier.fillMaxSize(),
                    )
                    VideoOverlay(
                        isPlaying = isPlaying, isLoading = isLoading, showControls = showControls,
                        positionMs = positionMs, durationMs = durationMs, ar = ar,
                        hasPlayer = true,
                        onTogglePlay = { togglePlay() },
                        onSeek = { frac -> current?.seekTo((frac * durationMs).toLong()) },
                        onFullscreen = null,
                    )
                }
            }
        }
        // No browser exit any more (v2.6.2): if even the download fails, only retry shows.
        if (downloadFailed) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (ar) "تعذّر تحميل الفيديو" else "Couldn't download the video",
                    color = sky.inkSoft, fontSize = 12.sp, modifier = Modifier.weight(1f),
                )
                GlassButton(
                    if (ar) "إعادة المحاولة" else "Retry",
                    onClick = {
                        // A corrupt cached file would fail the same way again: drop it and fetch fresh.
                        runCatching { downloadFile().delete() }
                        downloadAttempted = false
                        startDownload()
                    },
                    filled = true,
                )
            }
        }
    }
}

/**
 * The video overlay, Maknouni-style, shared by the inline player and
 * the fullscreen dialog: a big blue glowing centre play button while
 * paused, and a bottom bar (seek bar, mono current/total time, player
 * label, fullscreen button) that hides itself while playing. It is a
 * BoxScope extension because the bottom bar aligns to the video's
 * bottom edge. The bottom bar consumes its own taps so they never
 * reach the video's play/pause tap underneath.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.VideoOverlay(
    isPlaying: Boolean,
    isLoading: Boolean,
    showControls: Boolean,
    positionMs: Long,
    durationMs: Long,
    ar: Boolean,
    hasPlayer: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onFullscreen: (() -> Unit)?,
) {
    if (isLoading) {
        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(40.dp))
    } else if (!isPlaying) {
        Box(
            Modifier.size(64.dp)
                .shadow(16.dp, CircleShape, ambientColor = Color(0xFF3B82F6), spotColor = Color(0xFF3B82F6))
                .background(Color(0xFF3B82F6), CircleShape)
                .clickable { onTogglePlay() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
        }
    }
    if (hasPlayer && durationMs > 0 && (showControls || !isPlaying)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clickable { /* the bar handles its own taps */ }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Slider(
                value = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f),
                onValueChange = onSeek,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF3B82F6),
                    activeTrackColor = Color(0xFF3B82F6),
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp),
                    )
                }
                Text(mmss((positionMs / 1000).toInt(), ar), color = Color(0xFF3B82F6), fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Text(" / ", color = Color.White.copy(alpha = 0.3f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text(mmss((durationMs / 1000).toInt(), ar), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.weight(1f))
                Text(
                    "الأحمدي HD Player",
                    color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontWeight = FontWeight.Bold,
                )
                if (onFullscreen != null) {
                    IconButton(onClick = onFullscreen, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Fullscreen, contentDescription = if (ar) "ملء الشاشة" else "Fullscreen", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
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

/**
 * The comments bottom sheet for one post: the list, then the input at
 * the bottom. The list comes from Supabase ordered pinned-first, then
 * oldest-first (see PostsEngageApi.fetchComments) — the app only
 * DISPLAYS the pinned comment first; pinning itself happens on the
 * website /admin, there is no admin UI in the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsSheet(
    post: Post,
    ar: Boolean,
    deviceId: String,
    onCommentPosted: () -> Unit,
) {
    val context = LocalContext.current
    val sky = LocalSky.current
    val scope = rememberCoroutineScope()

    var comments by remember(post.id) { mutableStateOf<List<PostComment>?>(null) }
    var loading by remember(post.id) { mutableStateOf(true) }
    var loadFailed by remember(post.id) { mutableStateOf(false) }
    // The author name is asked once and remembered in SharedPreferences;
    // it is prefilled here and can still be changed.
    var author by remember(post.id) { mutableStateOf(PostsEngageApi.getAuthorName(context)) }
    var body by remember(post.id) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sendFailed by remember { mutableStateOf(false) }

    fun loadComments() {
        scope.launch {
            loading = true
            loadFailed = false
            runCatching { PostsEngageApi.fetchComments(post.id) }
                .onSuccess { comments = it; loading = false }
                .onFailure { loading = false; loadFailed = true }
        }
    }

    LaunchedEffect(post.id) { loadComments() }

    fun sendComment() {
        val text = body.trim()
        if (text.isEmpty() || sending) return
        val name = author.trim().ifBlank { if (ar) "زائر" else "Guest" }
        sending = true
        sendFailed = false
        scope.launch {
            runCatching {
                if (author.trim().isNotBlank()) PostsEngageApi.saveAuthorName(context, author.trim())
                PostsEngageApi.insertComment(post.id, name, text, deviceId)
            }.onSuccess {
                body = ""
                sending = false
                onCommentPosted()
                loadComments()
            }.onFailure {
                sending = false
                sendFailed = true
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().fillMaxHeight(0.85f)
            .padding(horizontal = 16.dp).padding(bottom = 16.dp),
    ) {
        Text(
            if (ar) "التعليقات" else "Comments",
            color = sky.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
        )
        if (post.title.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(post.title, color = sky.inkSoft, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        when {
            loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = sky.ink)
            }
            loadFailed -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (ar) "تعذّر تحميل التعليقات" else "Couldn't load the comments", color = sky.ink, fontSize = 15.sp)
                    Spacer(Modifier.height(12.dp))
                    GlassButton(if (ar) "إعادة المحاولة" else "Retry", { loadComments() }, true)
                }
            }
            comments.isNullOrEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    if (ar) "لا توجد تعليقات بعد — كن أول من يعلّق" else "No comments yet — be the first to comment",
                    color = sky.inkSoft, fontSize = 14.sp,
                )
            }
            else -> LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(comments!!, key = { it.id.ifBlank { it.body.hashCode().toString() } }) { comment ->
                    CommentRow(comment, ar)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = author,
            onValueChange = { author = it.take(50) },
            label = { Text(if (ar) "الاسم" else "Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = body,
            onValueChange = { body = it.take(500) },
            label = { Text(if (ar) "اكتب تعليقاً…" else "Write a comment…") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4,
            supportingText = {
                Text(
                    "${formatCount(body.length, ar)} / ${formatCount(500, ar)}",
                    color = sky.inkSoft, fontSize = 11.sp,
                )
            },
        )
        if (sendFailed) {
            Text(
                if (ar) "تعذّر إرسال التعليق — حاول مجدداً" else "Couldn't send the comment — try again",
                color = Color(0xFFE5484D), fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            GlassButton(
                if (sending) {
                    if (ar) "جارٍ الإرسال…" else "Sending…"
                } else {
                    if (ar) "إرسال" else "Send"
                },
                onClick = { sendComment() },
                filled = true,
            )
        }
    }
}

/** One comment: author + body + relative date, with a gold «مثبّت» badge when pinned. */
@Composable
private fun CommentRow(comment: PostComment, ar: Boolean) {
    val sky = LocalSky.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                comment.authorName.ifBlank { if (ar) "زائر" else "Guest" },
                color = sky.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
            if (comment.pinned) {
                Spacer(Modifier.width(8.dp))
                Text(
                    if (ar) "مثبّت" else "Pinned",
                    color = Color(0xFF14171C), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(EngageGold, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            val date = formatPostDate(comment.createdAtRaw, ar)
            if (date.isNotBlank()) {
                Text(date, color = sky.inkSoft, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(comment.body, color = sky.ink, fontSize = 14.sp)
    }
}
