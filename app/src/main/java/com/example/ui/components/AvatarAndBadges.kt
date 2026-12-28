package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.data.ImageEncoder
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MessageStatus
import com.example.ui.theme.LocalHuzaifchatColors
import kotlin.math.abs

private val AvatarPalette = listOf(
    Color(0xFF0F6B66),
    Color(0xFFD95B43),
    Color(0xFF2B6B84),
    Color(0xFF5D538A),
    Color(0xFF2F7D4E),
    Color(0xFFB56E22),
)

@Composable
fun UserAvatar(
    name: String,
    photoUrl: String?,
    size: Dp = 48.dp,
    showOnlineDot: Boolean = false,
    isOnline: Boolean = false,
    ringColor: Color = MaterialTheme.colorScheme.surface,
    photoBase64: String? = null,
    modifier: Modifier = Modifier,
) {
    val chatColors = LocalHuzaifchatColors.current
    val initials = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "H" }
    val bgColor = AvatarPalette[abs(name.hashCode()) % AvatarPalette.size]
    val customBitmap = rememberBase64Bitmap(photoBase64)

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp,
            )
            if (customBitmap != null) {
                Image(
                    bitmap = customBitmap.asImageBitmap(),
                    contentDescription = "$name profile photo",
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else if (!photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = "$name profile photo",
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        if (showOnlineDot && isOnline) {
            val dotSize = (size * 0.28f).coerceIn(10.dp, 15.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(chatColors.onlineDot)
                    .border(2.dp, ringColor, CircleShape)
            )
        }
    }
}

@Composable
fun MessageStatusTicks(
    status: MessageStatus,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
) {
    val chatColors = LocalHuzaifchatColors.current
    when (status) {
        MessageStatus.SENT -> Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = "Sent",
            tint = chatColors.mutedTick,
            modifier = modifier.size(size),
        )
        MessageStatus.DELIVERED -> Icon(
            imageVector = Icons.Filled.DoneAll,
            contentDescription = "Delivered",
            tint = chatColors.mutedTick,
            modifier = modifier.size(size),
        )
        MessageStatus.READ -> Icon(
            imageVector = Icons.Filled.DoneAll,
            contentDescription = "Read",
            tint = chatColors.readTick,
            modifier = modifier.size(size),
        )
    }
}

@Composable
fun HuzaifchatLogoMark(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_huzaifchat_brand)
    } else null

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Color(0xFF0F6967)),
        contentAlignment = Alignment.Center,
    ) {
        if (previewPainter != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = this.size.width
                val h = this.size.height
                val barW = w * 0.22f
                val corner = CornerRadius(barW / 2f, barW / 2f)
                drawRoundRect(
                    color = Color(0xFF9EECE2),
                    topLeft = Offset(w * 0.22f, h * 0.20f),
                    size = Size(barW, h * 0.60f),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = Color(0xFF9EECE2),
                    topLeft = Offset(w * 0.56f, h * 0.20f),
                    size = Size(barW, h * 0.60f),
                    cornerRadius = corner,
                )
                val spark = Path().apply {
                    moveTo(w * 0.16f, h * 0.56f)
                    lineTo(w * 0.49f, h * 0.36f)
                    lineTo(w * 0.51f, h * 0.52f)
                    lineTo(w * 0.84f, h * 0.40f)
                    lineTo(w * 0.48f, h * 0.64f)
                    lineTo(w * 0.46f, h * 0.48f)
                    close()
                }
                drawPath(spark, Color(0xFFD95B43))
            }
        } else {
            AsyncImage(
                model = R.drawable.img_huzaifchat_brand,
                contentDescription = "Huzaifchat logo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
fun TypingDotsBubble(
    modifier: Modifier = Modifier,
) {
    val chatColors = LocalHuzaifchatColors.current
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "typing_phase",
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
            .background(chatColors.incomingBubble)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0..2) {
            val dist = abs(phase - (i + 0.5f))
            val bounce = (1f - dist.coerceIn(0f, 1f))
            Box(
                modifier = Modifier
                    .offset(y = (-4f * bounce).dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f + 0.55f * bounce)
                    )
            )
        }
    }
}
