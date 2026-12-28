package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.example.data.ImageEncoder

/**
 * Returns a decoded Base64 bitmap immediately if already in the LRU cache,
 * otherwise decodes off the main thread on Dispatchers.Default so frames never drop
 * or trigger SurfaceSyncGroup timeouts.
 */
@Composable
fun rememberBase64Bitmap(base64: String?): Bitmap? {
    val clean = base64?.takeIf { it.isNotBlank() }
    val cached = ImageEncoder.getCachedBase64Bitmap(clean)
    val state by produceState(initialValue = cached, key1 = clean) {
        value = if (clean == null) {
            null
        } else {
            ImageEncoder.decodeBase64BitmapAsync(clean)
        }
    }
    return cached ?: state
}
