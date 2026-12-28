package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.GroupIconPresets
import com.example.data.ImageEncoder

fun groupIconVector(iconKey: String): ImageVector = when (iconKey) {
    "coral_spark" -> Icons.Rounded.AutoAwesome
    "slate_work" -> Icons.Rounded.Work
    "amber_star" -> Icons.Rounded.Star
    "forest_leaf" -> Icons.Rounded.Park
    "plum_wave" -> Icons.Rounded.Waves
    else -> Icons.Rounded.Groups
}

fun groupIconColor(iconKey: String): Color {
    val preset = GroupIconPresets.firstOrNull { it.key == iconKey } ?: GroupIconPresets.first()
    return Color(preset.bgHex)
}

@Composable
fun GroupAvatar(
    iconKey: String,
    groupName: String,
    photoBase64: String? = null,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
) {
    val decodedPhoto: Bitmap? = rememberBase64Bitmap(photoBase64)
    val bgColor = groupIconColor(iconKey)
    val icon = groupIconVector(iconKey)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        if (decodedPhoto != null) {
            Image(
                bitmap = decodedPhoto.asImageBitmap(),
                contentDescription = groupName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = groupName,
                tint = Color.White,
                modifier = Modifier.size(size * 0.52f),
            )
        }
    }
}
