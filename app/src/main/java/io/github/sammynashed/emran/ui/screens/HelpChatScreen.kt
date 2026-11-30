package io.github.sammynashed.emran.ui.screens

import android.app.Application
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.ChatBubble
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import io.github.sammynashed.emran.data.helpchat.HelpChatJson
import io.github.sammynashed.emran.data.helpchat.HelpChatRepository
import io.github.sammynashed.emran.data.local.model.HelpChatMessageEntity
import io.github.sammynashed.emran.ui.design.GlassBackButton
import io.github.sammynashed.emran.ui.design.LocalSky
import io.github.sammynashed.emran.ui.localization.LocalAppLanguage
import io.github.sammynashed.emran.ui.share.ShareCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** Gold of the approved previews, also the app's classic gold family. */
private val HelpGold = Color(0xFFC9A227)
private val HelpGoldDark = Color(0xFF14171C)
private val ReadBlue = Color(0xFF53BDEC)
private val DangerRed = Color(0xFFFF6B6B)

/** The emoji the bot reacts with, and the ones the user can pick. */
private val ReactionEmojis = listOf("❤️", "👍", "😂", "😮", "😢", "🙏")

private val PickerEmojis = listOf(
    "😊", "😂", "❤️", "👍", "🙏", "😍", "🥰", "😢",
    "😮", "😅", "🤲", "🕌", "📖", "🌙", "⭐", "✨",
    "👏", "💪", "🎉", "🔥", "💯", "👌", "🙌", "🤝",
    "😇", "🤔", "😴", "🤗", "😎", "🥺", "😭", "😤",
    "🕋", "☪️", "🌹", "💐", "🌸", "🍀", "🌞", "🌙",
)

/** Poll cadence while the chat is open (same polling approach as the app's other network features). */
private const val POLL_INTERVAL_MS = 2_000L

class HelpChatViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = HelpChatRepository(application)
    val sessionKey: String = repo.sessionKey

    val messages: StateFlow<List<HelpChatMessageEntity>> = repo.messages
        .map { list -> dedupeVisible(list.filter { !it.hiddenLocally }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The bot is working on an answer while any of my messages is 'processing'. */
    val isTyping: StateFlow<Boolean> = messages
        .map { list -> list.any { it.direction == "user" && it.status == "processing" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    // Double-tap guard for the send button (same text within a second = one send).
    private var lastSentText: String? = null
    private var lastSentAtMs: Long = 0L

    // ---- voice playback (one at a time) ----
    var playingId by mutableStateOf<String?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var playingPositionMs by mutableIntStateOf(0)
        private set
    var playingDurationMs by mutableIntStateOf(0)
        private set
    private var player: MediaPlayer? = null
    private var positionJob: Job? = null

    // ---- voice recording ----
    var recording by mutableStateOf(false)
        private set
    var recordingSeconds by mutableIntStateOf(0)
        private set
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingJob: Job? = null

    init {
        // Cache-first: Room shows instantly; this loop revalidates against
        // Supabase and flushes the outbox every 2 s while the screen is open.
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                runCatching { repo.syncFromServer() }
                runCatching { repo.sendPending() }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun sendText(text: String, replyToLocalId: String?) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        // Double-tap guard: the same text twice within a second is one send.
        val now = System.currentTimeMillis()
        if (trimmed == lastSentText && now - lastSentAtMs < 1_000) return
        lastSentText = trimmed
        lastSentAtMs = now
        viewModelScope.launch(Dispatchers.IO) {
            repo.sendText(trimmed, replyToLocalId)
            runCatching { repo.sendPending() }
        }
    }

    /** A failed message is retried in place — never as a second row. */
    fun retryMessage(localId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.retryMessage(localId)
            runCatching { repo.sendPending() }
        }
    }

    fun sendImage(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.sendImage(uri)
            runCatching { repo.sendPending() }
        }
    }

    fun toggleReaction(localId: String, emoji: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repo.toggleReaction(localId, emoji) }
        }
    }

    fun deleteForMe(localId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repo.deleteForMe(localId) }
        }
    }

    fun deleteForEveryone(localId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repo.deleteForEveryone(localId) }
        }
    }

    fun togglePin(localId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repo.togglePin(localId) }
        }
    }

    fun startRecording() {
        if (recording) return
        val app = getApplication<Application>()
        val file = File(app.cacheDir, "helpchat-voice-${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(app)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioEncodingBitRate(64_000)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
        } catch (_: Exception) {
            runCatching { rec.release() }
            file.delete()
            return
        }
        recorder = rec
        recordingFile = file
        recordingSeconds = 0
        recording = true
        recordingJob = viewModelScope.launch {
            while (recording) {
                delay(1_000)
                recordingSeconds++
            }
        }
    }

    /** Stops the take; [send] true sends it, false discards it. */
    fun stopRecording(send: Boolean) {
        if (!recording) return
        recording = false
        recordingJob?.cancel()
        recordingJob = null
        val rec = recorder
        recorder = null
        val file = recordingFile
        recordingFile = null
        val seconds = recordingSeconds
        try {
            rec?.stop()
        } catch (_: Exception) {
            // A take shorter than a second has nothing to stop.
        }
        runCatching { rec?.release() }
        if (!send || file == null || !file.exists() || seconds < 1) {
            file?.delete()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.sendVoice(file, seconds)
            runCatching { repo.sendPending() }
        }
    }

    fun togglePlay(msg: HelpChatMessageEntity) {
        val source = msg.mediaUrl ?: msg.localMediaPath ?: return
        if (playingId == msg.localId) {
            if (playing) {
                player?.pause()
                playing = false
            } else {
                player?.start()
                playing = true
                startPositionPolling()
            }
            return
        }
        stopPlayer()
        val mp = MediaPlayer()
        player = mp
        playingId = msg.localId
        playingPositionMs = 0
        playingDurationMs = (msg.voiceDurationSec * 1000).coerceAtLeast(0)
        mp.setOnPreparedListener {
            playingDurationMs = if (mp.duration > 0) mp.duration else playingDurationMs
            mp.start()
            playing = true
            startPositionPolling()
        }
        mp.setOnCompletionListener {
            playing = false
            playingPositionMs = 0
        }
        mp.setOnErrorListener { _, _, _ ->
            stopPlayer()
            true
        }
        try {
            mp.setDataSource(source)
            mp.prepareAsync()
        } catch (_: Exception) {
            stopPlayer()
        }
    }

    private fun startPositionPolling() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            while (playing) {
                playingPositionMs = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
                delay(250)
            }
        }
    }

    private fun stopPlayer() {
        positionJob?.cancel()
        positionJob = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        playingId = null
        playing = false
        playingPositionMs = 0
    }

    override fun onCleared() {
        stopPlayer()
        if (recording) {
            recording = false
            recordingJob?.cancel()
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recordingFile?.delete()
        }
        super.onCleared()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HelpChatScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val ar = lang == "ar"
    val sky = LocalSky.current
    val clipboard = LocalClipboardManager.current
    val viewModel: HelpChatViewModel = viewModel()

    val messages by viewModel.messages.collectAsState()
    val isTyping by viewModel.isTyping.collectAsState()

    // WhatsApp behaviour: the list is anchored at the newest message, and it
    // jumps back to the bottom when the keyboard opens or a new message
    // arrives while the user is already near the bottom.
    val listState = rememberLazyListState()
    // Keyboard visibility without the Compose WindowInsets.ime API (it does
    // not resolve in this project's Compose version): watch the visible
    // display frame — with adjustResize it shrinks above the keyboard.
    val view = LocalView.current
    var imeVisible by remember { mutableStateOf(false) }
    DisposableEffect(view) {
        val rect = android.graphics.Rect()
        val listener = android.view.ViewTreeObserver.OnGlobalLayoutListener {
            view.getWindowVisibleDisplayFrame(rect)
            val screenHeight = view.resources.displayMetrics.heightPixels
            imeVisible = screenHeight - rect.bottom > screenHeight * 0.15
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        listener.onGlobalLayout()
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    LaunchedEffect(imeVisible) {
        if (imeVisible) listState.animateScrollToItem(0)
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && listState.firstVisibleItemIndex <= 2) {
            listState.animateScrollToItem(0)
        }
    }

    // While this screen is composed, heartbeat so the background sync
    // worker knows a reply arriving now is already being seen, and never
    // notifies for it. Stops the moment the user leaves the chat, so
    // replies after that do notify. (The 2 s poll loop in the ViewModel
    // already keeps the list live while the chat is open.)
    //
    // ONLY while RESUMED: a plain LaunchedEffect keeps running when the
    // app is backgrounded — Home / lock screen keeps the composition, so
    // the heartbeat kept firing from the background and told the worker
    // every reply was already seen. The worker then marked the reply as
    // notified and no notification ever arrived for it. repeatOnLifecycle
    // suspends this loop the moment the screen stops being resumed.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                io.github.sammynashed.emran.service.HelpChatSeen.markOpen(context)
                delay(5_000)
            }
        }
    }

    var text by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<HelpChatMessageEntity?>(null) }
    var sheetMessage by remember { mutableStateOf<HelpChatMessageEntity?>(null) }
    var emojiPickerOpen by remember { mutableStateOf(false) }
    var viewerMessage by remember { mutableStateOf<HelpChatMessageEntity?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // The real launcher icon, circular with a gold border — read at runtime,
    // the same technique as the v2.3.19 share-card icon fix.
    val launcherIcon = remember {
        ShareCard.loadLauncherIcon(context)?.asImageBitmap()
    }

    val byId = remember(messages) {
        val map = mutableMapOf<String, HelpChatMessageEntity>()
        for (m in messages) {
            map[m.localId] = m
            m.remoteId?.let { map[it] = m }
        }
        map
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.sendImage(uri)
    }
    val askMicPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startRecording()
    }

    BackHandler(enabled = sheetMessage != null || emojiPickerOpen || replyTarget != null) {
        when {
            sheetMessage != null -> sheetMessage = null
            emojiPickerOpen -> emojiPickerOpen = false
            else -> replyTarget = null
        }
    }

    // One IME consumer only: the root takes the keyboard inset (the manifest
    // sets adjustResize, so after a resize this is 0; on devices where the
    // window does not resize, this padding is what lifts the input bar).
    // It must NOT also sit on the input row — that double-counted the inset
    // and floated the input bar a whole keyboard-height above the keyboard.
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            // ---- header: back, the real app icon in a gold circle, name, state ----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassBackButton(onBack)
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .border(2.dp, HelpGold, CircleShape)
                        .background(sky.ink.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (launcherIcon != null) {
                        androidx.compose.foundation.Image(
                            bitmap = launcherIcon,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            Icons.Outlined.ChatBubble, contentDescription = null,
                            tint = HelpGold, modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "مساعد الأحمدي AI",
                        color = sky.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (isTyping) (if (ar) "يكتب…" else "typing…")
                        else (if (ar) "● متصل الآن" else "● Online"),
                        color = if (isTyping) HelpGold else Color(0xFF5BD58A),
                        fontSize = 12.sp, maxLines = 1,
                    )
                }
            }

            // ---- messages (newest at the bottom, like WhatsApp) ----
            // WhatsApp spacing: a clear gap when the sender changes, a small
            // one between consecutive bubbles from the same sender — never a
            // uniform pile. The gap is computed per item against the bubble
            // shown directly above it (index+1 in the reversed list).
            val reversed = messages.asReversed()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                reverseLayout = true,
            ) {
                if (isTyping) {
                    item(key = "typing") { TypingBubble() }
                }
                itemsIndexed(reversed, key = { _, it -> it.localId }) { index, msg ->
                    val above = reversed.getOrNull(index + 1)
                    val gap = if (above == null || above.direction != msg.direction) 10.dp else 2.dp
                    Column {
                        Spacer(Modifier.height(gap))
                        MessageRow(
                            msg = msg,
                            replyTarget = msg.replyToId?.let { byId[it] },
                            ownSessionKey = viewModel.sessionKey,
                            isPlaying = viewModel.playingId == msg.localId && viewModel.playing,
                            playingPositionMs = if (viewModel.playingId == msg.localId) viewModel.playingPositionMs else 0,
                            playingDurationMs = if (viewModel.playingId == msg.localId) viewModel.playingDurationMs else (msg.voiceDurationSec * 1000),
                            onReply = { replyTarget = it },
                            onLongPress = { sheetMessage = it },
                            onTogglePlay = { viewModel.togglePlay(it) },
                            onRetry = { viewModel.retryMessage(it.localId) },
                            onImageClick = { viewerMessage = it },
                        )
                    }
                }
            }

            // ---- reply target strip ----
            replyTarget?.let { target ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                        .background(sky.ink.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.width(3.dp).height(28.dp)
                            .background(HelpGold, RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (target.direction == "user") (if (ar) "أنت" else "You")
                            else "مساعد الأحمدي AI",
                            color = HelpGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            messageSnippet(target, ar),
                            color = sky.inkSoft, fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { replyTarget = null }) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = sky.inkSoft)
                    }
                }
            }

            // ---- emoji picker (inserts emoji into the message text) ----
            if (emojiPickerOpen) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    modifier = Modifier.fillMaxWidth().height(180.dp)
                        .padding(horizontal = 8.dp),
                ) {
                    items(PickerEmojis) { emoji ->
                        Box(
                            Modifier.size(44.dp).clickable {
                                text += emoji
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(emoji, fontSize = 24.sp)
                        }
                    }
                }
            }

            // ---- recording bar / input bar ----
            if (viewModel.recording) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        .background(Color(0xFF7A1F1F).copy(alpha = 0.25f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).background(DangerRed, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        formatDuration(viewModel.recordingSeconds),
                        color = sky.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    )
                    Text(
                        if (ar) " — جارٍ التسجيل…" else " — recording…",
                        color = sky.inkSoft, fontSize = 13.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { viewModel.stopRecording(send = false) }) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = sky.ink)
                    }
                    IconButton(onClick = { viewModel.stopRecording(send = true) }) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send, contentDescription = null,
                            tint = HelpGold, modifier = Modifier.size(24.dp),
                        )
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { pickImage.launch("image/*") }) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = HelpGold)
                    }
                    IconButton(onClick = { emojiPickerOpen = !emojiPickerOpen }) {
                        Icon(
                            Icons.Filled.Mood, contentDescription = null,
                            tint = if (emojiPickerOpen) HelpGold else sky.inkSoft,
                        )
                    }
                    TextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp, max = 120.dp),
                        placeholder = {
                            Text(
                                if (ar) "اكتب رسالتك..." else "Type a message...",
                                color = sky.inkSoft, fontSize = 14.sp,
                            )
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = sky.ink.copy(alpha = 0.10f),
                            unfocusedContainerColor = sky.ink.copy(alpha = 0.10f),
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = sky.ink,
                            unfocusedTextColor = sky.ink,
                            cursorColor = HelpGold,
                        ),
                        shape = RoundedCornerShape(24.dp),
                    )
                    if (text.isNotBlank()) {
                        IconButton(onClick = {
                            viewModel.sendText(text, replyTarget?.localId)
                            text = ""
                            replyTarget = null
                            emojiPickerOpen = false
                        }) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send, contentDescription = null,
                                tint = HelpGold, modifier = Modifier.size(26.dp),
                            )
                        }
                    } else {
                        IconButton(onClick = {
                            if (ContextCompat.checkSelfPermission(
                                    context, android.Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                viewModel.startRecording()
                            } else {
                                askMicPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                            }
                        }) {
                            Icon(Icons.Filled.Mic, contentDescription = null, tint = HelpGold)
                        }
                    }
                }
            }
        }

        // ---- long-press sheet: reactions + actions ----
        sheetMessage?.let { target ->
            ModalBottomSheet(
                onDismissRequest = { sheetMessage = null },
                sheetState = sheetState,
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        for (emoji in ReactionEmojis) {
                            Box(
                                Modifier.size(46.dp).clickable {
                                    viewModel.toggleReaction(target.localId, emoji)
                                    sheetMessage = null
                                },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(emoji, fontSize = 28.sp)
                            }
                        }
                    }
                    SheetAction(
                        icon = Icons.AutoMirrored.Filled.Reply,
                        label = if (ar) "الرد على الرسالة" else "Reply",
                    ) {
                        replyTarget = target
                        sheetMessage = null
                    }
                    if (target.kind == "text" && target.content.isNotBlank()) {
                        SheetAction(
                            icon = Icons.Filled.ContentCopy,
                            label = if (ar) "نسخ النص" else "Copy text",
                        ) {
                            clipboard.setText(AnnotatedString(target.content))
                            sheetMessage = null
                        }
                    }
                    SheetAction(
                        icon = Icons.Filled.PushPin,
                        label = if (target.pinnedLocally) {
                            if (ar) "إلغاء التثبيت" else "Unpin"
                        } else {
                            if (ar) "تثبيت الرسالة" else "Pin message"
                        },
                    ) {
                        viewModel.togglePin(target.localId)
                        sheetMessage = null
                    }
                    SheetAction(
                        icon = Icons.Filled.Delete,
                        label = if (ar) "حذف لديّ فقط" else "Delete for me",
                    ) {
                        viewModel.deleteForMe(target.localId)
                        sheetMessage = null
                    }
                    SheetAction(
                        icon = Icons.Filled.DeleteForever,
                        label = if (ar) "حذف لدى الجميع" else "Delete for everyone",
                        danger = true,
                    ) {
                        viewModel.deleteForEveryone(target.localId)
                        sheetMessage = null
                    }
                }
            }
        }

        // ---- fullscreen image viewer (tap a photo, like WhatsApp) ----
        viewerMessage?.let { msg ->
            FullscreenImageViewer(msg = msg, onClose = { viewerMessage = null })
        }
    }
}

@Composable
private fun SheetAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val sky = LocalSky.current
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (danger) DangerRed else sky.ink,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            color = if (danger) DangerRed else sky.ink,
            fontSize = 15.sp,
        )
    }
}

/** «يكتب» with three dots bouncing in turn, like WhatsApp/Messenger. */
@Composable
private fun TypingBubble() {
    val sky = LocalSky.current
    val transition = rememberInfiniteTransition(label = "helpchat-typing")
    val offsets = List(3) { i ->
        transition.animateFloat(
            initialValue = 0f,
            targetValue = -6f,
            animationSpec = infiniteRepeatable(
                animation = tween(450, delayMillis = i * 150),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot$i",
        )
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
    ) {
        Row(
            Modifier.background(sky.ink.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("يكتب", color = sky.inkSoft, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            for (i in 0..2) {
                Box(
                    Modifier.size(7.dp)
                        .graphicsLayer { translationY = offsets[i].value }
                        .background(sky.inkSoft, CircleShape)
                )
                if (i < 2) Spacer(Modifier.width(4.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(
    msg: HelpChatMessageEntity,
    replyTarget: HelpChatMessageEntity?,
    ownSessionKey: String,
    isPlaying: Boolean,
    playingPositionMs: Int,
    playingDurationMs: Int,
    onReply: (HelpChatMessageEntity) -> Unit,
    onLongPress: (HelpChatMessageEntity) -> Unit,
    onTogglePlay: (HelpChatMessageEntity) -> Unit,
    onRetry: (HelpChatMessageEntity) -> Unit,
    onImageClick: (HelpChatMessageEntity) -> Unit,
) {
    val sky = LocalSky.current
    val ar = LocalAppLanguage.current == "ar"
    val isMine = msg.direction == "user"
    // Failed = my message that never reached the server after repeated tries.
    // It shows a red mark and retries in place on tap — never a second row.
    val isFailed = isMine && msg.remoteId == null && msg.status == "failed"
    var offsetX by remember(msg.localId) { mutableFloatStateOf(0f) }
    val reactions = remember(msg.reactionsJson) {
        HelpChatJson.jsonToReactions(msg.reactionsJson)
            .filterValues { it.isNotEmpty() }
    }

    Column(
        Modifier.fillMaxWidth()
            .pointerInput(msg.localId) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(offsetX) > 90f) onReply(msg)
                        offsetX = 0f
                    },
                    onDragCancel = { offsetX = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        offsetX = (offsetX + dragAmount).coerceIn(-160f, 160f)
                    },
                )
            }
            .graphicsLayer { translationX = offsetX },
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        if (msg.pinnedLocally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.PushPin, contentDescription = null,
                    tint = sky.inkSoft, modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (ar) "مثبّتة" else "Pinned",
                    color = sky.inkSoft, fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(2.dp))
        }
        Box(
            Modifier
                .widthIn(max = 300.dp)
                .let {
                    // A deleted-for-everyone message keeps its place but shows
                    // only the placeholder; it has no actions.
                    if (msg.deletedForEveryone) it else it.combinedClickable(
                        onClick = {
                            when {
                                isFailed -> onRetry(msg)
                                msg.kind == "voice" -> onTogglePlay(msg)
                                msg.kind == "image" -> onImageClick(msg)
                            }
                        },
                        onLongClick = { onLongPress(msg) },
                    )
                }
                .background(
                    if (msg.deletedForEveryone) sky.ink.copy(alpha = 0.06f)
                    else if (isMine) HelpGold
                    else sky.ink.copy(alpha = 0.10f),
                    RoundedCornerShape(
                        topStart = 16.dp, topEnd = 16.dp,
                        bottomStart = if (isMine) 16.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 16.dp,
                    ),
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Column {
                if (msg.deletedForEveryone) {
                    Text(
                        if (ar) "تم حذف هذه الرسالة" else "This message was deleted",
                        color = sky.inkSoft, fontSize = 14.sp,
                        fontStyle = FontStyle.Italic,
                    )
                } else {
                    // Quoted reply, when this message answers another one.
                    replyTarget?.let { target ->
                        Column(
                            Modifier.fillMaxWidth()
                                .background(
                                    if (isMine) Color.Black.copy(alpha = 0.15f)
                                    else sky.ink.copy(alpha = 0.08f),
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                if (target.direction == "user") (if (ar) "أنت" else "You")
                                else "مساعد الأحمدي AI",
                                color = if (isMine) HelpGoldDark else HelpGold,
                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            Text(
                                messageSnippet(target, ar),
                                color = if (isMine) HelpGoldDark.copy(alpha = 0.8f) else sky.inkSoft,
                                fontSize = 13.sp, maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    when (msg.kind) {
                        "image" -> ImageBubble(msg, isMine)
                        "voice" -> VoiceBubble(
                            msg = msg,
                            isMine = isMine,
                            isPlaying = isPlaying,
                            playingPositionMs = playingPositionMs,
                            playingDurationMs = playingDurationMs,
                            onTogglePlay = { onTogglePlay(msg) },
                        )
                        else -> Text(
                            msg.content,
                            color = if (isMine) HelpGoldDark else sky.ink,
                            fontSize = 15.sp,
                        )
                    }
                    // Time + ticks inside the bubble's bottom corner (WhatsApp):
                    // clock while it is still in the outbox, ✓ sent, ✓✓
                    // delivered, blue ✓✓ read; a red mark when it failed.
                    Row(
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            formatTime(msg.createdAt, ar),
                            color = (if (isMine) HelpGoldDark else sky.inkSoft)
                                .copy(alpha = 0.7f),
                            fontSize = 11.sp,
                        )
                        if (isMine) {
                            Spacer(Modifier.width(4.dp))
                            if (isFailed) {
                                Icon(
                                    Icons.Filled.Error, contentDescription = null,
                                    tint = DangerRed,
                                    modifier = Modifier.size(14.dp),
                                )
                            } else if (msg.remoteId == null) {
                                Icon(
                                    Icons.Filled.Schedule, contentDescription = null,
                                    tint = HelpGoldDark.copy(alpha = 0.7f),
                                    modifier = Modifier.size(14.dp),
                                )
                            } else {
                                Text(
                                    when (msg.status) {
                                        "answered" -> "✓✓"
                                        "processing" -> "✓✓"
                                        else -> "✓"
                                    },
                                    color = if (msg.status == "answered") ReadBlue
                                    else HelpGoldDark.copy(alpha = 0.7f),
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
        // A failed send says so out loud and retries on tap — it never sits
        // on the clock forever.
        if (isFailed) {
            Spacer(Modifier.height(3.dp))
            Row(
                Modifier.clickable { onRetry(msg) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Error, contentDescription = null,
                    tint = DangerRed, modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (ar) "فشل الإرسال — اضغط لإعادة المحاولة"
                    else "Send failed — tap to retry",
                    color = DangerRed, fontSize = 12.sp,
                )
            }
        }
        // Reaction pills under the bubble.
        if (reactions.isNotEmpty() && !msg.deletedForEveryone) {
            Spacer(Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((emoji, keys) in reactions) {
                    val mine = ownSessionKey in keys
                    Box(
                        Modifier
                            .background(
                                if (mine) HelpGold.copy(alpha = 0.25f)
                                else sky.ink.copy(alpha = 0.10f),
                                RoundedCornerShape(12.dp),
                            )
                            .border(
                                1.dp,
                                if (mine) HelpGold else Color.Transparent,
                                RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            if (keys.size > 1) "$emoji ${keys.size}" else emoji,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageBubble(msg: HelpChatMessageEntity, isMine: Boolean) {
    val sky = LocalSky.current
    val model: Any? = msg.mediaUrl ?: msg.localMediaPath?.let { File(it) }
    Column {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 220.dp, height = 160.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
        } else {
            Box(
                Modifier.size(width = 220.dp, height = 120.dp)
                    .background(sky.ink.copy(alpha = 0.08f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("…", color = sky.inkSoft, fontSize = 20.sp)
            }
        }
        if (msg.content.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                msg.content,
                color = if (isMine) HelpGoldDark else sky.ink,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun VoiceBubble(
    msg: HelpChatMessageEntity,
    isMine: Boolean,
    isPlaying: Boolean,
    playingPositionMs: Int,
    playingDurationMs: Int,
    onTogglePlay: () -> Unit,
) {
    val sky = LocalSky.current
    val totalSec = (playingDurationMs / 1000).coerceAtLeast(msg.voiceDurationSec)
    val shownSec = if (isPlaying) (playingPositionMs / 1000) else totalSec
    // Decorative bars, like a voice note; the real waveform is not stored.
    val bars = remember { listOf(10, 18, 24, 14, 20, 8, 16, 22, 12, 19, 9, 15, 21, 11) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(if (isMine) HelpGoldDark else HelpGold)
                .clickable { onTogglePlay() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = if (isMine) HelpGold else HelpGoldDark,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.height(26.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (h in bars) {
                Box(
                    Modifier.width(3.dp).height(h.dp)
                        .background(
                            (if (isMine) HelpGoldDark else sky.ink).copy(alpha = 0.75f),
                            RoundedCornerShape(2.dp),
                        )
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            formatDuration(shownSec),
            color = if (isMine) HelpGoldDark.copy(alpha = 0.8f) else sky.inkSoft,
            fontSize = 12.sp,
        )
    }
}

private fun messageSnippet(msg: HelpChatMessageEntity, ar: Boolean): String {
    if (msg.deletedForEveryone) return if (ar) "تم حذف هذه الرسالة" else "This message was deleted"
    return when (msg.kind) {
        "image" -> if (ar) "صورة" else "Photo"
        "voice" -> if (ar) "رسالة صوتية" else "Voice message"
        else -> msg.content
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%d:%02d".format(m, s)
}

private fun formatTime(millis: Long, ar: Boolean): String {
    // 12-hour clock, not 24: «٠٤:٣٢ م» in Arabic, «04:32 PM» in English.
    val locale = if (ar) Locale("ar") else Locale.ENGLISH
    return SimpleDateFormat("hh:mm a", locale).format(Date(millis))
}

/**
 * Render-time dedupe safety net (the real merge happens in the repository's
 * sync): one row per server id, and a local echo is dropped when its server
 * row already arrived. Matching is one-to-one (each server row absorbs at
 * most one echo) so sending the same text twice never collapses two real
 * messages into one.
 */
private fun dedupeVisible(list: List<HelpChatMessageEntity>): List<HelpChatMessageEntity> {
    val serverRows = mutableListOf<HelpChatMessageEntity>()
    val seenRemote = HashSet<String>()
    val echoes = mutableListOf<HelpChatMessageEntity>()
    for (m in list) {
        val remote = m.remoteId
        if (remote != null) {
            if (seenRemote.add(remote)) serverRows.add(m)
        } else {
            echoes.add(m)
        }
    }
    val usedServer = HashSet<String>()
    val kept = serverRows.toMutableList()
    for (echo in echoes) {
        val match = serverRows.firstOrNull { s ->
            s.remoteId !in usedServer &&
                s.direction == echo.direction && s.kind == echo.kind &&
                s.content == echo.content &&
                s.createdAt in echo.createdAt..(echo.createdAt + 10 * 60 * 1000)
        }
        if (match?.remoteId != null) {
            usedServer.add(match.remoteId)
        } else {
            kept.add(echo)
        }
    }
    return kept.sortedBy { it.createdAt }
}

/**
 * Fullscreen photo viewer (WhatsApp style): black background, the photo
 * fitted to the screen, pinch-to-zoom, drag down to close, a close button,
 * and the system back button. Voice notes and files keep their own
 * behaviour — tapping a voice bubble plays it.
 */
@Composable
private fun FullscreenImageViewer(msg: HelpChatMessageEntity, onClose: () -> Unit) {
    val model: Any? = msg.mediaUrl ?: msg.localMediaPath?.let { File(it) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    BackHandler(onBack = onClose)
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (model != null) {
                AsyncImage(
                    model = model,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .pointerInput(Unit) {
                            var downPan = 0f
                            detectTransformGestures { _, pan, zoom, _ ->
                                if (zoom != 1f) {
                                    scale = (scale * zoom).coerceIn(1f, 4f)
                                    downPan = 0f
                                    if (scale <= 1f) offset = Offset.Zero
                                } else if (scale > 1f) {
                                    offset += pan
                                } else {
                                    // Not zoomed: a long drag down closes the viewer.
                                    downPan += pan.y
                                    if (downPan > 300f) onClose()
                                }
                            }
                        },
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
            ) {
                Icon(
                    Icons.Filled.Close, contentDescription = null,
                    tint = Color.White, modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}
