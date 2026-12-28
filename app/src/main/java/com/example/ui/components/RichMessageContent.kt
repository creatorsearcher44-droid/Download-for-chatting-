package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatMessage
import com.example.data.ImageEncoder
import com.example.data.StickerItem
import com.example.data.findSticker
import com.example.data.formatByteSize
import com.example.data.formatDurationMs

@Composable
fun RichMessageBody(
    message: ChatMessage,
    textColor: Color,
    accentColor: Color,
    isVoicePlaying: Boolean,
    voicePositionMs: Long,
    voiceDurationMs: Long,
    voiceSpeed: Float,
    onOpenPhoto: (base64: String, caption: String) -> Unit,
    onOpenVideo: (ChatMessage) -> Unit,
    onOpenDocument: (ChatMessage) -> Unit,
    onDownloadDocument: (ChatMessage) -> Unit,
    onToggleVoice: (ChatMessage) -> Unit,
    onCycleVoiceSpeed: () -> Unit,
    onMessageContact: (username: String) -> Unit,
    onOpenLocation: (lat: Double, lng: Double, label: String) -> Unit,
    onViewGroupInvite: (inviteCode: String) -> Unit,
) {
    when (message.messageType) {
        "image" -> {
            val bmp = rememberBase64Bitmap(message.mediaBase64)
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = message.text.ifBlank { "Photo message" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            message.mediaBase64?.let { onOpenPhoto(it, message.text) }
                        }
                        .testTag("message_image_preview"),
                )
            } else {
                Text("📷 Photo unavailable", color = textColor.copy(alpha = 0.7f))
            }
            if (message.text.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(text = message.text, color = textColor, style = MaterialTheme.typography.bodyMedium)
            }
        }

        "video" -> {
            val thumb = rememberBase64Bitmap(message.thumbBase64)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .clickable { onOpenVideo(message) }
                    .testTag("message_video_card"),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = "Video thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(190.dp),
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play video", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Videocam, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${formatDurationMs(message.mediaDurationMs)} · ${formatByteSize(message.mediaSizeBytes)}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            if (message.text.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(text = message.text, color = textColor, style = MaterialTheme.typography.bodyMedium)
            }
        }

        "document" -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth().testTag("message_document_card"),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = accentColor.copy(alpha = 0.16f),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Description, contentDescription = null, tint = accentColor)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = message.mediaFileName ?: "Document",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatByteSize(message.mediaSizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = textColor.copy(alpha = 0.7f),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onOpenDocument(message) },
                            modifier = Modifier.weight(1f).testTag("document_open_button"),
                        ) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onDownloadDocument(message) },
                            modifier = Modifier.weight(1f).testTag("document_download_button"),
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save", maxLines = 1)
                        }
                    }
                }
            }
        }

        "voice" -> {
            val totalMs = if (voiceDurationMs > 0L) voiceDurationMs else message.mediaDurationMs
            val progress = if (totalMs > 0L) (voicePositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).testTag("message_voice_card"),
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentColor,
                    contentColor = Color.White,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onToggleVoice(message) }
                        .testTag("voice_play_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isVoicePlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isVoicePlaying) "Pause voice note" else "Play voice note",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    LinearProgressIndicator(
                        progress = { if (voicePositionMs > 0L || isVoicePlaying) progress else 0f },
                        color = accentColor,
                        trackColor = textColor.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${formatDurationMs(if (voicePositionMs > 0L || isVoicePlaying) voicePositionMs else totalMs)} / ${formatDurationMs(totalMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.72f),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.16f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onCycleVoiceSpeed)
                        .testTag("voice_speed_button"),
                ) {
                    val label = if (voiceSpeed == 1.5f) "1.5x" else if (voiceSpeed >= 2f) "2x" else "1x"
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }

        "sticker" -> {
            val sticker = findSticker(message.stickerPackId, message.stickerId)
                ?: StickerItem(
                    packId = message.stickerPackId.orEmpty(),
                    id = message.stickerId.orEmpty(),
                    emoji = message.stickerEmoji.orEmpty().ifBlank { "🙂" },
                    label = "STICKER",
                    bgHex = 0xFFE8F5E9,
                    accentHex = 0xFF2E7D32,
                )
            StickerArtworkCard(
                sticker = sticker,
                modifier = Modifier.size(136.dp).testTag("message_sticker_card"),
            )
        }

        "contact" -> {
            val uname = message.contactUsername.orEmpty()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth().testTag("message_contact_card"),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.16f),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Person, contentDescription = null, tint = accentColor)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = message.contactName?.ifBlank { uname } ?: uname,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                            )
                            Text(
                                text = "@$uname",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                            )
                        }
                    }
                    if (uname.isNotBlank()) {
                        OutlinedButton(
                            onClick = { onMessageContact(uname) },
                            modifier = Modifier.fillMaxWidth().testTag("contact_card_message_button"),
                        ) {
                            Text("Message @$uname")
                        }
                    }
                }
            }
        }

        "location" -> {
            val lat = message.latitude
            val lng = message.longitude
            val label = message.locationLabel?.ifBlank { "Shared location" } ?: "Shared location"
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = lat != null && lng != null) {
                        if (lat != null && lng != null) onOpenLocation(lat, lng, label)
                    }
                    .testTag("message_location_card"),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF2E7D32).copy(alpha = 0.16f),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = Color(0xFF2E7D32))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                            )
                            if (lat != null && lng != null) {
                                Text(
                                    text = "%.5f, %.5f".format(lat, lng),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textColor.copy(alpha = 0.72f),
                                )
                            }
                        }
                    }
                    Text(
                        text = "Tap to open in Maps",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        "invite" -> {
            val code = message.inviteCode.orEmpty()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth().testTag("message_invite_card"),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.18f),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Groups, contentDescription = null, tint = accentColor)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = message.inviteGroupName?.ifBlank { "Group invite" } ?: "Group invite",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                            )
                            Text(
                                text = "Huzaifchat group invite link",
                                style = MaterialTheme.typography.labelSmall,
                                color = textColor.copy(alpha = 0.72f),
                            )
                        }
                    }
                    if (message.text.isNotBlank() && !message.text.startsWith("huzaifchat://")) {
                        Text(text = message.text, style = MaterialTheme.typography.bodySmall, color = textColor)
                    }
                    if (code.isNotBlank()) {
                        Button(
                            onClick = { onViewGroupInvite(code) },
                            modifier = Modifier.fillMaxWidth().testTag("invite_view_group_button"),
                        ) {
                            Text("View group", fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
