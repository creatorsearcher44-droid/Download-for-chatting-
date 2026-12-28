package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.CapturedLocation
import com.example.data.Chat
import com.example.data.FileSizeLimits
import com.example.data.ImageEncoder
import com.example.data.UserProfile
import com.example.data.VideoInspection
import com.example.data.formatByteSize
import com.example.data.formatDurationMs
import com.example.ui.viewmodel.PendingUpload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentPickerSheet(
    onPickGallery: () -> Unit,
    onCameraPhoto: () -> Unit,
    onCameraVideo: () -> Unit,
    onPickDocument: () -> Unit,
    onPickLocation: () -> Unit,
    onPickContact: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("attachment_picker_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Share attachment",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Free Firestore mode: photos compressed < 500 KB, documents & videos up to ${formatByteSize(FileSizeLimits.MAX_RAW_DOCUMENT_BYTES.toLong())}. Larger files require Firebase Storage (paid plan).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AttachmentOptionTile(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = "Gallery",
                    tint = Color(0xFF7B1FA2),
                    tag = "attach_gallery",
                    onClick = { onDismiss(); onPickGallery() },
                )
                AttachmentOptionTile(
                    icon = Icons.Outlined.CameraAlt,
                    label = "Photo",
                    tint = Color(0xFFC2185B),
                    tag = "attach_camera_photo",
                    onClick = { onDismiss(); onCameraPhoto() },
                )
                AttachmentOptionTile(
                    icon = Icons.Outlined.Videocam,
                    label = "Video",
                    tint = Color(0xFFD84315),
                    tag = "attach_camera_video",
                    onClick = { onDismiss(); onCameraVideo() },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AttachmentOptionTile(
                    icon = Icons.Outlined.Description,
                    label = "Document",
                    tint = Color(0xFF1565C0),
                    tag = "attach_document",
                    onClick = { onDismiss(); onPickDocument() },
                )
                AttachmentOptionTile(
                    icon = Icons.Outlined.LocationOn,
                    label = "Location",
                    tint = Color(0xFF2E7D32),
                    tag = "attach_location",
                    onClick = { onDismiss(); onPickLocation() },
                )
                AttachmentOptionTile(
                    icon = Icons.Outlined.Person,
                    label = "Contact",
                    tint = Color(0xFF00838F),
                    tag = "attach_contact",
                    onClick = { onDismiss(); onPickContact() },
                )
            }
        }
    }
}

@Composable
private fun AttachmentOptionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag(tag),
    ) {
        Surface(
            shape = CircleShape,
            color = tint.copy(alpha = 0.14f),
            modifier = Modifier.size(52.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun MediaCaptionPreviewDialog(
    photoUri: Uri? = null,
    videoInspection: VideoInspection? = null,
    onSend: (caption: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var caption by remember { mutableStateOf("") }
    val thumbBitmap = rememberBase64Bitmap(videoInspection?.thumbBase64)
    var photoBitmap by remember(photoUri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    androidx.compose.runtime.LaunchedEffect(photoUri) {
        if (photoUri != null) {
            photoBitmap = withContext(Dispatchers.IO) {
                try {
                    ImageEncoder.encodeChatPhoto(context, photoUri).getOrNull()?.first
                        ?.let { ImageEncoder.decodeBase64Bitmap(it) }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().testTag("media_preview_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (videoInspection != null) "Preview video" else "Preview photo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = photoBitmap ?: thumbBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Media preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (videoInspection != null) Icons.Outlined.Videocam else Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (videoInspection != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                        ) {
                            Text(
                                text = "${formatDurationMs(videoInspection.durationMs)} · ${formatByteSize(videoInspection.sizeBytes)}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                if (videoInspection != null && !videoInspection.fitsFreeLimit) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "This video (${formatByteSize(videoInspection.sizeBytes)}) exceeds the ${formatByteSize(FileSizeLimits.MAX_RAW_VIDEO_BYTES.toLong())} free Firestore limit. Larger videos require Firebase Storage (paid Blaze plan).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(500) },
                    label = { Text("Add a caption (optional)") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("media_caption_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSend(caption.trim()) },
                        enabled = videoInspection == null || videoInspection.fitsFreeLimit,
                        modifier = Modifier.testTag("media_preview_send_button"),
                    ) {
                        Text("Send")
                    }
                }
            }
        }
    }
}

@Composable
fun ActiveUploadsStrip(
    uploads: List<PendingUpload>,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uploads.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        uploads.forEach { item ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (item.isFailed) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth().testTag("upload_item_${item.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (item.isFailed) "${item.label} failed" else "Sending ${item.label}…",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.isFailed) {
                            Text(
                                text = item.error ?: "Tap retry",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { item.progress },
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                            )
                        }
                    }
                    if (item.isFailed) {
                        IconButton(
                            onClick = { onRetry(item.id) },
                            modifier = Modifier.testTag("upload_retry_${item.id}"),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Retry upload")
                        }
                    }
                    IconButton(
                        onClick = { onCancel(item.id) },
                        modifier = Modifier.testTag("upload_cancel_${item.id}"),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Cancel upload")
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceRecordingBar(
    elapsedMs: Long,
    isCanceling: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = if (isCanceling) MaterialTheme.colorScheme.errorContainer
        else MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.fillMaxWidth().testTag("voice_recording_bar"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Mic,
                    contentDescription = null,
                    tint = if (isCanceling) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatDurationMs(elapsedMs),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = if (isCanceling) "Release to cancel" else "← Slide left to cancel",
                style = MaterialTheme.typography.labelMedium,
                color = if (isCanceling) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
fun LocationPreviewDialog(
    location: CapturedLocation,
    onSend: (label: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var label by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.LocationOn, contentDescription = null) },
        title = { Text("Send current location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Coordinates: %.5f, %.5f".format(location.latitude, location.longitude),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Accuracy: ~${location.accuracyMeters.toInt()} m. Your location is only sent when you tap Send.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(100) },
                    label = { Text("Label (optional, e.g. Home)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("location_label_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(label) },
                modifier = Modifier.testTag("location_send_confirm"),
            ) { Text("Send location") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareContactSheet(
    contacts: List<UserProfile>,
    onSelect: (UserProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("share_contact_sheet"),
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = "Share contact (username only)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (contacts.isEmpty()) {
                Text(
                    text = "No contacts with usernames available yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(contacts, key = { it.userId }) { profile ->
                        ListItem(
                            headlineContent = { Text(profile.displayName.ifBlank { "Huzaifchat User" }) },
                            supportingContent = { Text("@${profile.username}") },
                            leadingContent = {
                                UserAvatar(
                                    name = profile.displayName,
                                    photoUrl = profile.photoUrl,
                                    photoBase64 = profile.photoBase64,
                                    size = 40.dp,
                                )
                            },
                            modifier = Modifier
                                .clickable {
                                    onSelect(profile)
                                    onDismiss()
                                }
                                .testTag("share_contact_${profile.username}"),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardMessageSheet(
    chats: List<Chat>,
    currentUserId: String,
    peerProfiles: Map<String, UserProfile>,
    onSelectTarget: (Chat) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("forward_message_sheet"),
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = "Forward to…",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            val eligible = remember(chats, currentUserId) {
                chats.filter { it.canUserSendMessage(currentUserId) }
            }
            if (eligible.isEmpty()) {
                Text(
                    text = "No chats available where you can send messages.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(eligible, key = { it.id }) { target ->
                        val title = target.displayTitleFor(currentUserId, peerProfiles)
                        ListItem(
                            headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(if (target.isGroup) "Group · ${target.effectiveMemberUids.size} members" else "Direct chat") },
                            leadingContent = {
                                if (target.isGroup) {
                                    GroupAvatar(
                                        groupName = title,
                                        iconKey = target.groupIconKey,
                                        photoBase64 = target.groupPhotoBase64,
                                        size = 40.dp,
                                    )
                                } else {
                                    val peerUid = target.otherMemberUid(currentUserId)
                                    val p = peerProfiles[peerUid]
                                    UserAvatar(
                                        name = title,
                                        photoUrl = p?.photoUrl ?: target.snippetFor(peerUid).photoUrl,
                                        photoBase64 = p?.photoBase64,
                                        size = 40.dp,
                                    )
                                }
                            },
                            modifier = Modifier
                                .clickable {
                                    onSelectTarget(target)
                                    onDismiss()
                                }
                                .testTag("forward_target_${target.id}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FullscreenPhotoDialog(
    base64: String,
    caption: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val bmp = rememberBase64Bitmap(base64)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.Black,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDownload) {
                        Text("Save", color = Color.White, fontSize = 14.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Full photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                    )
                }
                if (caption.isNotBlank()) {
                    Text(
                        text = caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                    )
                }
            }
        }
    }
}
