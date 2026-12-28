package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallMissed
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VolumeDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.CallRecord
import com.example.data.CallStatus
import com.example.data.CallType
import com.example.data.UserProfile
import com.example.data.formatDateHeader
import com.example.data.formatDurationMs
import com.example.data.formatTimeOnly
import com.example.ui.components.UserAvatar
import com.example.ui.viewmodel.ActiveCallPhase
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsScreen(
    currentUserId: String,
    callHistory: List<CallRecord>,
    contacts: List<UserProfile>,
    peerProfiles: Map<String, UserProfile>,
    onStartCall: (peerUid: String, name: String, photoUrl: String?, chatId: String, type: CallType) -> Unit,
    onDeleteCall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filterTab by remember { mutableIntStateOf(0) } // 0 = All, 1 = Missed
    val filtered = remember(callHistory, filterTab, currentUserId) {
        if (filterTab == 1) callHistory.filter { it.isMissedFor(currentUserId) || it.parsedStatus == CallStatus.NO_ANSWER || it.parsedStatus == CallStatus.BUSY }
        else callHistory
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Calls", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = filterTab == 0,
                onClick = { filterTab = 0 },
                label = { Text("All") },
                modifier = Modifier.testTag("calls_filter_all"),
            )
            FilterChip(
                selected = filterTab == 1,
                onClick = { filterTab = 1 },
                label = { Text("Missed") },
                modifier = Modifier.testTag("calls_filter_missed"),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(64.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Outlined.Call,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                        Text(
                            text = if (filterTab == 1) "No missed calls" else "No calls yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Start a free one-to-one voice or video call from any chat header or contact below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { call ->
                    val otherUid = call.otherUid(currentUserId)
                    val peer = peerProfiles[otherUid]
                    val name = peer?.displayName?.ifBlank { call.otherName(currentUserId) } ?: call.otherName(currentUserId)
                    val photoUrl = peer?.photoUrl ?: call.otherPhotoUrl(currentUserId)
                    val isOutgoing = call.isOutgoingFor(currentUserId)
                    val isBadStatus = call.parsedStatus == CallStatus.MISSED ||
                        call.parsedStatus == CallStatus.NO_ANSWER ||
                        call.parsedStatus == CallStatus.DECLINED ||
                        call.parsedStatus == CallStatus.BUSY
                    val dirIcon = when {
                        isBadStatus && !isOutgoing -> Icons.AutoMirrored.Outlined.CallMissed
                        isOutgoing -> Icons.AutoMirrored.Outlined.CallMade
                        else -> Icons.AutoMirrored.Outlined.CallReceived
                    }
                    val dirColor = if (isBadStatus) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

                    ListItem(
                        leadingContent = {
                            UserAvatar(
                                name = name,
                                photoUrl = photoUrl,
                                photoBase64 = peer?.photoBase64,
                                size = 46.dp,
                            )
                        },
                        headlineContent = {
                            Text(
                                text = name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isBadStatus && !isOutgoing) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        supportingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = dirIcon,
                                    contentDescription = null,
                                    tint = dirColor,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                val whenText = if (call.createdAt != null) {
                                    "${formatDateHeader(call.createdAt)} · ${formatTimeOnly(call.createdAt)}"
                                } else ""
                                Text(
                                    text = "${call.statusLabelFor(currentUserId)}${if (whenText.isNotBlank()) " · $whenText" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        onStartCall(
                                            otherUid,
                                            name,
                                            photoUrl,
                                            call.chatId,
                                            if (call.isVideo) CallType.VIDEO else CallType.VOICE,
                                        )
                                    },
                                    modifier = Modifier.testTag("call_history_callback_${call.id}"),
                                ) {
                                    Icon(
                                        imageVector = if (call.isVideo) Icons.Outlined.Videocam else Icons.Outlined.Call,
                                        contentDescription = if (call.isVideo) "Video call $name" else "Voice call $name",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteCall(call.id) },
                                    modifier = Modifier.testTag("call_history_delete_${call.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete call record",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("call_history_row_${call.id}"),
                    )
                }
            }

            if (contacts.isNotEmpty()) {
                item {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text(
                        text = "Start a call",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                items(contacts, key = { "contact_${it.userId}" }) { contact ->
                    ListItem(
                        leadingContent = {
                            UserAvatar(
                                name = contact.displayName,
                                photoUrl = contact.photoUrl,
                                photoBase64 = contact.photoBase64,
                                size = 42.dp,
                            )
                        },
                        headlineContent = { Text(contact.displayName.ifBlank { "Contact" }) },
                        supportingContent = {
                            if (contact.username.isNotBlank()) Text("@${contact.username}")
                        },
                        trailingContent = {
                            Row {
                                IconButton(
                                    onClick = {
                                        onStartCall(contact.userId, contact.displayName, contact.photoUrl, "", CallType.VOICE)
                                    },
                                    modifier = Modifier.testTag("calls_contact_voice_${contact.userId}"),
                                ) {
                                    Icon(Icons.Outlined.Call, contentDescription = "Voice call", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = {
                                        onStartCall(contact.userId, contact.displayName, contact.photoUrl, "", CallType.VIDEO)
                                    },
                                    modifier = Modifier.testTag("calls_contact_video_${contact.userId}"),
                                ) {
                                    Icon(Icons.Outlined.Videocam, contentDescription = "Video call", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun CallOverlayHost(
    phase: ActiveCallPhase,
    currentUserId: String,
    peerProfiles: Map<String, UserProfile>,
    eglBase: EglBase,
    localVideoTrack: VideoTrack?,
    remoteVideoTrack: VideoTrack?,
    connectionState: String,
    elapsedSec: Long,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    isCameraEnabled: Boolean,
    onAccept: (CallRecord) -> Unit,
    onDecline: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onDismissEnded: () -> Unit,
) {
    when (phase) {
        ActiveCallPhase.Idle -> Unit
        is ActiveCallPhase.Incoming -> {
            val call = phase.call
            val peer = peerProfiles[call.callerId]
            val callerName = peer?.displayName?.ifBlank { call.callerName } ?: call.callerName
            IncomingCallScreen(
                callerName = callerName,
                callerPhotoUrl = peer?.photoUrl ?: call.callerPhotoUrl,
                callerPhotoBase64 = peer?.photoBase64,
                isVideo = call.isVideo,
                onAccept = { onAccept(call) },
                onDecline = onDecline,
            )
        }
        is ActiveCallPhase.Outgoing -> {
            val call = phase.call
            val peer = peerProfiles[call.calleeId]
            val peerName = peer?.displayName?.ifBlank { call.calleeName } ?: call.calleeName
            ActiveCallScreen(
                peerName = peerName,
                peerPhotoUrl = peer?.photoUrl ?: call.calleePhotoUrl,
                peerPhotoBase64 = peer?.photoBase64,
                isVideo = call.isVideo,
                statusText = "Calling…",
                eglBase = eglBase,
                localVideoTrack = localVideoTrack,
                remoteVideoTrack = remoteVideoTrack,
                isMuted = isMuted,
                isSpeakerOn = isSpeakerOn,
                isCameraEnabled = isCameraEnabled,
                onToggleMute = onToggleMute,
                onToggleSpeaker = onToggleSpeaker,
                onToggleCamera = onToggleCamera,
                onSwitchCamera = onSwitchCamera,
                onEnd = onEnd,
            )
        }
        is ActiveCallPhase.InCall -> {
            val call = phase.call
            val otherUid = call.otherUid(currentUserId)
            val peer = peerProfiles[otherUid]
            val peerName = peer?.displayName?.ifBlank { call.otherName(currentUserId) } ?: call.otherName(currentUserId)
            val label = if (elapsedSec > 0L) formatDurationMs(elapsedSec * 1000L) else connectionState
            ActiveCallScreen(
                peerName = peerName,
                peerPhotoUrl = peer?.photoUrl ?: call.otherPhotoUrl(currentUserId),
                peerPhotoBase64 = peer?.photoBase64,
                isVideo = call.isVideo,
                statusText = label,
                eglBase = eglBase,
                localVideoTrack = localVideoTrack,
                remoteVideoTrack = remoteVideoTrack,
                isMuted = isMuted,
                isSpeakerOn = isSpeakerOn,
                isCameraEnabled = isCameraEnabled,
                onToggleMute = onToggleMute,
                onToggleSpeaker = onToggleSpeaker,
                onToggleCamera = onToggleCamera,
                onSwitchCamera = onSwitchCamera,
                onEnd = onEnd,
            )
        }
        is ActiveCallPhase.Ended -> {
            val call = phase.call
            val otherUid = call.otherUid(currentUserId)
            val peer = peerProfiles[otherUid]
            val peerName = peer?.displayName?.ifBlank { call.otherName(currentUserId) } ?: call.otherName(currentUserId)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E1B1E))
                    .clickable(onClick = onDismissEnded)
                    .testTag("call_ended_overlay"),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    UserAvatar(
                        name = peerName,
                        photoUrl = peer?.photoUrl ?: call.otherPhotoUrl(currentUserId),
                        photoBase64 = peer?.photoBase64,
                        size = 96.dp,
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(peerName, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(phase.reason, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun IncomingCallScreen(
    callerName: String,
    callerPhotoUrl: String?,
    callerPhotoBase64: String?,
    isVideo: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val pulse by rememberInfiniteTransition(label = "ring").animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A2422), Color(0xFF0D171A), Color(0xFF071012))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("incoming_call_screen"),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = if (isVideo) "Incoming video call" else "Incoming voice call",
                    color = Color(0xFF80CBC4),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = callerName,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .scale(pulse)
                        .clip(CircleShape)
                        .border(2.dp, Color(0xFF26A69A).copy(alpha = 0.5f), CircleShape),
                )
                UserAvatar(
                    name = callerName,
                    photoUrl = callerPhotoUrl,
                    photoBase64 = callerPhotoBase64,
                    size = 128.dp,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CallRoundAction(
                    icon = Icons.Filled.CallEnd,
                    label = "Decline",
                    bgColor = Color(0xFFE53935),
                    tag = "incoming_decline_button",
                    onClick = onDecline,
                )
                CallRoundAction(
                    icon = if (isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                    label = "Accept",
                    bgColor = Color(0xFF2E7D32),
                    tag = "incoming_accept_button",
                    onClick = onAccept,
                )
            }
        }
    }
}

@Composable
private fun ActiveCallScreen(
    peerName: String,
    peerPhotoUrl: String?,
    peerPhotoBase64: String?,
    isVideo: Boolean,
    statusText: String,
    eglBase: EglBase,
    localVideoTrack: VideoTrack?,
    remoteVideoTrack: VideoTrack?,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    isCameraEnabled: Boolean,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onEnd: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0A2422), Color(0xFF0B1416), Color(0xFF070C0E)))
            )
            .testTag("active_call_screen"),
    ) {
        if (isVideo && remoteVideoTrack != null) {
            WebRtcVideoSurface(
                videoTrack = remoteVideoTrack,
                eglBase = eglBase,
                mirror = false,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                UserAvatar(
                    name = peerName,
                    photoUrl = peerPhotoUrl,
                    photoBase64 = peerPhotoBase64,
                    size = 128.dp,
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    text = peerName,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = statusText,
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        // Top overlay pill for video calls
        if (isVideo) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(16.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(peerName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(statusText, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                }
            }
        }

        // Local camera preview PiP (video calls only)
        if (isVideo && isCameraEnabled && localVideoTrack != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(width = 104.dp, height = 148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
            ) {
                WebRtcVideoSurface(
                    videoTrack = localVideoTrack,
                    eglBase = eglBase,
                    mirror = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Bottom controls
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.Black.copy(alpha = if (isVideo) 0.55f else 0.35f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CallControlCircle(
                    icon = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDesc = if (isMuted) "Unmute" else "Mute",
                    active = isMuted,
                    tag = "call_mute_button",
                    onClick = onToggleMute,
                )
                CallControlCircle(
                    icon = if (isSpeakerOn) Icons.Filled.VolumeUp else Icons.Outlined.VolumeDown,
                    contentDesc = if (isSpeakerOn) "Speaker off" else "Speaker on",
                    active = isSpeakerOn,
                    tag = "call_speaker_button",
                    onClick = onToggleSpeaker,
                )
                if (isVideo) {
                    CallControlCircle(
                        icon = if (isCameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                        contentDesc = if (isCameraEnabled) "Turn camera off" else "Turn camera on",
                        active = !isCameraEnabled,
                        tag = "call_camera_toggle_button",
                        onClick = onToggleCamera,
                    )
                    CallControlCircle(
                        icon = Icons.Filled.Cameraswitch,
                        contentDesc = "Switch camera",
                        active = false,
                        tag = "call_switch_camera_button",
                        onClick = onSwitchCamera,
                    )
                }
                Surface(
                    onClick = onEnd,
                    shape = CircleShape,
                    color = Color(0xFFE53935),
                    contentColor = Color.White,
                    modifier = Modifier.size(56.dp).testTag("call_end_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.CallEnd, contentDescription = "End call", modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlCircle(
    icon: ImageVector,
    contentDesc: String,
    active: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) Color.White else Color.White.copy(alpha = 0.2f),
        contentColor = if (active) Color(0xFF102022) else Color.White,
        modifier = Modifier.size(50.dp).testTag(tag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDesc, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun CallRoundAction(
    icon: ImageVector,
    label: String,
    bgColor: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = bgColor,
            contentColor = Color.White,
            modifier = Modifier.size(68.dp).testTag(tag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, modifier = Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun WebRtcVideoSurface(
    videoTrack: VideoTrack,
    eglBase: EglBase,
    mirror: Boolean,
    modifier: Modifier = Modifier,
) {
    key(videoTrack, eglBase) {
        val rendererHolder = remember { arrayOfNulls<SurfaceViewRenderer>(1) }
        DisposableEffect(Unit) {
            onDispose {
                rendererHolder[0]?.let { r ->
                    try { videoTrack.removeSink(r) } catch (_: Exception) {}
                    try { r.release() } catch (_: Exception) {}
                }
                rendererHolder[0] = null
            }
        }
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                SurfaceViewRenderer(ctx).apply {
                    init(eglBase.eglBaseContext, null)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setMirror(mirror)
                    setEnableHardwareScaler(true)
                    videoTrack.addSink(this)
                    rendererHolder[0] = this
                }
            },
            update = { renderer ->
                renderer.setMirror(mirror)
            },
        )
    }
}
