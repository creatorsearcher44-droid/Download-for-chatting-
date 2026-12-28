package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FreeStickerPacks
import com.example.data.StickerItem

private data class EmojiCategory(val label: String, val emojis: List<String>)

private val EmojiCategories = listOf(
    EmojiCategory(
        "Smileys",
        listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
            "🙂", "😉", "😊", "😇", "🥰", "😍", "🤩", "😘",
            "😋", "😛", "😜", "🤪", "🤔", "🤗", "🤭", "🤫",
            "😴", "😌", "😎", "🤓", "🥳", "🥺", "😢", "😭",
            "😤", "😡", "😱", "🤯", "😳", "😬", "🙏", "🤝",
        ),
    ),
    EmojiCategory(
        "Hearts",
        listOf(
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
            "💖", "💗", "💓", "💞", "💕", "💘", "💝", "💟",
            "🔥", "✨", "⭐", "🌟", "💫", "💯", "🎉", "🎊",
            "🎈", "🎁", "🏆", "🥇", "👏", "🙌", "💪", "🫶",
        ),
    ),
    EmojiCategory(
        "Gestures",
        listOf(
            "👍", "👎", "👌", "🤌", "🤏", "✌️", "🤞", "🤟",
            "🤘", "🤙", "👈", "👉", "👆", "👇", "☝️", "👋",
            "🤚", "🖐️", "✋", "👏", "🙌", "👐", "🤲", "🙏",
            "✍️", "💅", "🤳", "💪", "👀", "🧠", "🫡", "🫶",
        ),
    ),
    EmojiCategory(
        "Daily",
        listOf(
            "☕", "🍵", "🍕", "🍔", "🍟", "🌮", "🍣", "🍜",
            "🍰", "🍩", "🍪", "🍓", "🍉", "🥑", "🏠", "🚗",
            "✈️", "🌍", "☀️", "🌙", "🌈", "⛈️", "🎵", "🎧",
            "📱", "💻", "📚", "📝", "⏰", "📍", "💡", "🔑",
        ),
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiPickerSheet(
    onEmojiSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    onStickerSelected: ((StickerItem) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Emoji, 1 = Stickers
    var selectedCategory by remember { mutableIntStateOf(0) }
    var selectedPack by remember { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("emoji_picker_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            if (onStickerSelected != null) {
                TabRow(
                    selectedTabIndex = modeTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    Tab(
                        selected = modeTab == 0,
                        onClick = { modeTab = 0 },
                        text = { Text("Emoji") },
                        modifier = Modifier.testTag("picker_tab_emoji"),
                    )
                    Tab(
                        selected = modeTab == 1,
                        onClick = { modeTab = 1 },
                        text = { Text("Stickers") },
                        modifier = Modifier.testTag("picker_tab_stickers"),
                    )
                }
            }

            if (modeTab == 0 || onStickerSelected == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EmojiCategories.forEachIndexed { index, category ->
                        FilterChip(
                            selected = selectedCategory == index,
                            onClick = { selectedCategory = index },
                            label = { Text(category.label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("emoji_tab_${category.label.lowercase()}"),
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                ) {
                    items(EmojiCategories[selectedCategory].emojis) { emoji ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onEmojiSelected(emoji) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = emoji, fontSize = 26.sp)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FreeStickerPacks.forEachIndexed { idx, pack ->
                        FilterChip(
                            selected = selectedPack == idx,
                            onClick = { selectedPack = idx },
                            label = { Text("${pack.badgeEmoji} ${pack.title}", style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("sticker_pack_${pack.id}"),
                        )
                    }
                }
                val activePack = FreeStickerPacks[selectedPack]
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                ) {
                    items(activePack.stickers, key = { "${it.packId}:${it.id}" }) { sticker ->
                        StickerArtworkCard(
                            sticker = sticker,
                            onClick = {
                                onStickerSelected(sticker)
                                onDismiss()
                            },
                            modifier = Modifier
                                .aspectRatio(1f)
                                .testTag("sticker_cell_${sticker.id}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StickerArtworkCard(
    sticker: StickerItem,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bg = Color(sticker.bgHex)
    val accent = Color(sticker.accentHex)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = bg,
        tonalElevation = 1.dp,
        modifier = modifier
            .border(1.5.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(8.dp),
        ) {
            Text(text = sticker.emoji, fontSize = 36.sp)
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = sticker.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 9.sp),
                    color = accent,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
