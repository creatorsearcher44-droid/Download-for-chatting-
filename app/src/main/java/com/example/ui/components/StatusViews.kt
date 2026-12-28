package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ImageEncoder
import com.example.data.StatusBgPresets
import com.example.data.StatusFontOptions
import com.example.data.StatusUpdate
import com.example.data.StatusViewerEntry
import com.example.data.formatRelativeAgo
import com.example.data.formatRemainingTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StatusRingAvatar(
    name: String,
    photoUrl: String?,
    hasStatus: Boolean,
    isViewed: Boolean = false,
    showAddBadge: Boolean = false,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier,
) {
    val ringColor = when {
        !hasStatus -> MaterialTheme.colorScheme.outlineVariant
        isViewed -> MaterialTheme.colorScheme.outlineVariant
        else -> MaterialTheme.colorScheme.primary
    }
    val bg = MaterialTheme.colorScheme.surface

    Box(modifier = modifier.size(size + 6.dp), contentAlignment = Alignment.Center) {
        if (hasStatus) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = ringColor,
                    style = Stroke(width = if (isViewed) 2.dp.toPx() else 2.8.dp.toPx()),
                )
            }
        }
        UserAvatar(
            name = name,
            photoUrl = photoUrl,
            size = size,
            showOnlineDot = false,
            isOnline = false,
            ringColor = bg,
        )
        if (showAddBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Add status",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

fun parseHexColor(hex: String?, fallback: Color = Color(0xFF0F6967)): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: IllegalArgumentException) {
        fallback
    }
}

fun statusFontStyle(fontStyleKey: String, base: TextStyle): TextStyle = when (fontStyleKey) {
    "serif" -> base.copy(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontStyle = FontStyle.Normal,
    )
    "mono" -> base.copy(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontStyle = FontStyle.Normal,
    )
    "bold" -> base.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontStyle = FontStyle.Normal,
    )
    "italic" -> base.copy(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontStyle = FontStyle.Italic,
    )
    else -> base.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontStyle = FontStyle.Normal,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusViewerOverlay(
    statuses: List<StatusUpdate>,
    currentUserId: String,
    onMarkViewed: (StatusUpdate) -> Unit,
    onReply: (status: StatusUpdate, replyText: String, onResult: (Boolean) -> Unit) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (statuses.isEmpty()) {
        onDismiss()
        return
    }
    val context = LocalContext.current
    var index by remember(statuses.firstOrNull()?.authorId) { mutableIntStateOf(0) }
    val safeIndex = index.coerceIn(0, statuses.lastIndex)
    val current = statuses[safeIndex]
    val isMine = current.authorId == currentUserId

    var progress by remember(current.id) { mutableFloatStateOf(0f) }
    var showViewersSheet by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showReplyEmojiPicker by remember { mutableStateOf(false) }
    var replyText by remember(current.id) { mutableStateOf("") }
    var replyFocused by remember { mutableStateOf(false) }
    var isSendingReply by remember { mutableStateOf(false) }

    val isPaused = showViewersSheet || showDeleteDialog || showReplyEmojiPicker || replyFocused || replyText.isNotEmpty() || isSendingReply

    // Record view once per unseen contact status
    LaunchedEffect(current.id) {
        if (!isMine && !current.hasViewed(currentUserId)) {
            onMarkViewed(current)
        }
    }

    // Auto-advance timer (pauses smoothly while user reads viewers, confirms delete, or types a reply)
    LaunchedEffect(current.id, statuses.size, isPaused) {
        if (isPaused) return@LaunchedEffect
        val totalSteps = 50
        val startStep = (progress * totalSteps).toInt().coerceIn(0, totalSteps - 1)
        for (step in startStep until totalSteps) {
            delay(100L)
            progress = (step + 1).toFloat() / totalSteps.toFloat()
        }
        if (safeIndex < statuses.lastIndex) {
            index = safeIndex + 1
        } else {
            onDismiss()
        }
    }

    val decodedBitmap: Bitmap? = rememberBase64Bitmap(current.imageBase64)
    val bgColor = if (current.isPhoto) Color(0xFF0B1416) else parseHexColor(current.bgColorHex)
    val viewers = remember(current.viewers, current.authorId) { current.viewerEntries() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .testTag("status_viewer_overlay"),
        ) {
            // Content
            if (current.isPhoto && decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap.asImageBitmap(),
                    contentDescription = current.text.ifBlank { "Photo status" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val baseTextStyle = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = if (current.text.length < 60) 30.sp else 22.sp,
                    lineHeight = if (current.text.length < 60) 40.sp else 30.sp,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = current.text,
                        style = statusFontStyle(current.fontStyle, baseTextStyle),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // Tap zones for previous / next (behind top & bottom overlays)
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(0.35f)
                        .fillMaxSize()
                        .clickable {
                            if (safeIndex > 0) {
                                index = safeIndex - 1
                            } else {
                                progress = 0f
                            }
                        }
                )
                Box(
                    modifier = Modifier
                        .weight(0.65f)
                        .fillMaxSize()
                        .clickable {
                            if (safeIndex < statuses.lastIndex) {
                                index = safeIndex + 1
                            } else {
                                onDismiss()
                            }
                        }
                )
            }

            // Top progress + author bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.30f))
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    statuses.forEachIndexed { idx, _ ->
                        val segmentProgress = when {
                            idx < safeIndex -> 1f
                            idx == safeIndex -> progress
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { segmentProgress },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(
                        name = current.authorName,
                        photoUrl = current.authorPhotoUrl,
                        size = 38.dp,
                        showOnlineDot = false,
                        isOnline = false,
                        ringColor = Color.Transparent,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isMine) "My status" else current.authorName,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${formatRelativeAgo(current.createdAt)} · ${formatRemainingTime(current.expiresAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                    if (current.allowSharing || isMine) {
                        IconButton(
                            onClick = {
                                val shareBody = buildString {
                                    if (current.text.isNotBlank()) append(current.text)
                                    else append("Shared status from ${current.authorName.ifBlank { "Huzaifchat" }}")
                                    append("\n\n— Shared via Huzaifchat")
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareBody)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share status"))
                            },
                            modifier = Modifier.testTag("status_viewer_share_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share status",
                                tint = Color.White,
                            )
                        }
                    }
                    if (isMine && current.id.isNotBlank()) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.testTag("status_viewer_delete_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete status",
                                tint = Color.White,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("status_viewer_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close status",
                            tint = Color.White,
                        )
                    }
                }
            }

            // Bottom overlay: caption + (author viewer count pill OR contact reply bar)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = if (current.isPhoto && current.text.isNotBlank() || !isMine) 0.50f else 0.25f))
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (current.isPhoto && current.text.isNotBlank()) {
                    Text(
                        text = current.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                }

                if (isMine) {
                    Surface(
                        onClick = { showViewersSheet = true },
                        shape = RoundedCornerShape(24.dp),
                        color = Color.White.copy(alpha = 0.20f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("status_viewers_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = "Viewers",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (viewers.size == 1) "1 view" else "${viewers.size} views",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showReplyEmojiPicker = true },
                                    modifier = Modifier.testTag("status_reply_emoji_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.EmojiEmotions,
                                        contentDescription = "Insert emoji",
                                        tint = Color.White,
                                    )
                                }
                                TextField(
                                    value = replyText,
                                    onValueChange = { replyText = it.take(500) },
                                    placeholder = {
                                        Text(
                                            text = "Reply to ${current.authorName.substringBefore(" ")}…",
                                            color = Color.White.copy(alpha = 0.72f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    singleLine = true,
                                    colors = TextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        cursorColor = Color.White,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .onFocusChanged { replyFocused = it.isFocused }
                                        .testTag("status_reply_input"),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        val canSend = replyText.trim().isNotEmpty() && !isSendingReply
                        Surface(
                            onClick = {
                                if (!canSend) return@Surface
                                val msg = replyText.trim()
                                isSendingReply = true
                                onReply(current, msg) { success ->
                                    isSendingReply = false
                                    replyFocused = false
                                    if (success) {
                                        replyText = ""
                                        onDismiss()
                                    }
                                }
                            },
                            enabled = canSend,
                            shape = CircleShape,
                            color = if (canSend) MaterialTheme.colorScheme.primary
                            else Color.White.copy(alpha = 0.2f),
                            contentColor = Color.White,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("status_reply_send_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isSendingReply) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send status reply",
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReplyEmojiPicker) {
        EmojiPickerSheet(
            onEmojiSelected = { emoji -> replyText = (replyText + emoji).take(500) },
            onDismiss = { showReplyEmojiPicker = false },
        )
    }

    if (showViewersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showViewersSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("status_viewers_sheet"),
        ) {
            StatusViewersSheetContent(viewers = viewers)
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete this status?") },
            text = { Text("It will be removed immediately for everyone who can see it.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        val nextListSize = statuses.size - 1
                        onDelete(current.id)
                        if (nextListSize <= 0) onDismiss()
                        else index = safeIndex.coerceAtMost(nextListSize - 1)
                    },
                    modifier = Modifier.testTag("confirm_delete_status_button"),
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StatusViewersSheetContent(viewers: List<StatusViewerEntry>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 28.dp),
    ) {
        Text(
            text = "Viewed by ${viewers.size}",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        if (viewers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No views yet. Contacts who open your status will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
            ) {
                items(viewers, key = { it.userId }) { viewer ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                    ) {
                        UserAvatar(
                            name = viewer.displayName,
                            photoUrl = viewer.photoUrl,
                            size = 42.dp,
                            showOnlineDot = false,
                            isOnline = false,
                            ringColor = MaterialTheme.colorScheme.surface,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = viewer.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatRelativeAgo(viewer.viewedAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewStatusSheet(
    isPosting: Boolean,
    initialPhotoMode: Boolean = false,
    onPostText: (text: String, bgColorHex: String, fontStyle: String) -> Unit,
    onPostPhoto: (caption: String, imageBase64: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isPhotoMode by remember(initialPhotoMode) { mutableStateOf(initialPhotoMode) }
    var statusText by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf(StatusBgPresets.first()) }
    var selectedFontKey by remember { mutableStateOf(StatusFontOptions.first().key) }
    var encodedPhoto by remember { mutableStateOf<String?>(null) }
    var photoPreview by remember { mutableStateOf<Bitmap?>(null) }
    var encodingError by remember { mutableStateOf<String?>(null) }
    var isEncoding by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isEncoding = true
        encodingError = null
        scope.launch {
            ImageEncoder.encodeStatusPhoto(context, uri)
                .onSuccess { base64 ->
                    encodedPhoto = base64
                    photoPreview = ImageEncoder.decodeBase64BitmapAsync(base64)
                }
                .onFailure { err ->
                    encodingError = err.message ?: "Could not load selected photo."
                }
            isEncoding = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("new_status_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "New 24-hour status",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Visible only to people you have chatted with. Disappears after 24 hours.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            // Mode toggle chips
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = !isPhotoMode,
                    onClick = { isPhotoMode = false },
                    label = { Text("Text") },
                    leadingIcon = {
                        Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("status_mode_text_chip"),
                )
                FilterChip(
                    selected = isPhotoMode,
                    onClick = { isPhotoMode = true },
                    label = { Text("Photo") },
                    leadingIcon = {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("status_mode_photo_chip"),
                )
            }

            Spacer(Modifier.height(14.dp))

            if (!isPhotoMode) {
                // Live text status preview card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = parseHexColor(selectedHex),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = statusText.ifBlank { "Type your update below…" },
                            style = statusFontStyle(selectedFontKey, MaterialTheme.typography.titleLarge),
                            color = Color.White.copy(alpha = if (statusText.isBlank()) 0.65f else 1f),
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Background",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusBgPresets.forEach { hex ->
                        val selected = selectedHex == hex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .then(
                                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { selectedHex = hex },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Font style",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusFontOptions.forEach { opt ->
                        FilterChip(
                            selected = selectedFontKey == opt.key,
                            onClick = { selectedFontKey = opt.key },
                            label = {
                                Text(
                                    text = opt.label,
                                    style = statusFontStyle(opt.key, MaterialTheme.typography.labelLarge),
                                )
                            },
                            modifier = Modifier.testTag("status_font_chip_${opt.key}"),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = statusText,
                    onValueChange = { statusText = it.take(500) },
                    label = { Text("What's on your mind?") },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    supportingText = { Text("${statusText.length}/500") },
                    trailingIcon = {
                        IconButton(
                            onClick = { showEmojiPicker = true },
                            modifier = Modifier.testTag("status_text_emoji_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EmojiEmotions,
                                contentDescription = "Insert emoji",
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_text_input"),
                )
            } else {
                // Photo status picker + preview
                val preview = photoPreview
                if (preview != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0B1416)),
                    ) {
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = "Selected status photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isEncoding && !isPosting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pick_status_photo_button"),
                ) {
                    if (isEncoding) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Preparing photo…")
                    } else {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (preview == null) "Choose photo" else "Change photo")
                    }
                }
                if (encodingError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = encodingError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = statusText,
                    onValueChange = { statusText = it.take(500) },
                    label = { Text("Caption (optional)") },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = {
                        IconButton(
                            onClick = { showEmojiPicker = true },
                            modifier = Modifier.testTag("status_caption_emoji_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EmojiEmotions,
                                contentDescription = "Insert emoji",
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_caption_input"),
                )
            }

            Spacer(Modifier.height(16.dp))
            val canPost = if (!isPhotoMode) {
                statusText.trim().isNotEmpty() && !isPosting
            } else {
                !encodedPhoto.isNullOrBlank() && !isPosting && !isEncoding
            }
            Button(
                onClick = {
                    if (!isPhotoMode) {
                        onPostText(statusText.trim(), selectedHex, selectedFontKey)
                    } else {
                        encodedPhoto?.let { onPostPhoto(statusText.trim(), it) }
                    }
                },
                enabled = canPost,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("post_status_button"),
            ) {
                if (isPosting) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Posting…")
                } else {
                    Text("Post status")
                }
            }
        }
    }

    if (showEmojiPicker) {
        EmojiPickerSheet(
            onEmojiSelected = { emoji -> statusText = (statusText + emoji).take(500) },
            onDismiss = { showEmojiPicker = false },
        )
    }
}
