package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GlassSurfaceVariant

enum class EmojiCategory(val title: String) {
    SMILEYS("ابتسامات"),
    BUSINESS("أعمال وريادة"),
    GESTURES("إيماءات وقلوب"),
    ALGERIA("الجزائر ورموز")
}

@Composable
fun EmojiPickerDrawer(
    onSelectEmoji: (String) -> Unit,
    onBackspace: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf(EmojiCategory.SMILEYS) }

    val smileysList = remember {
        listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "😇",
            "🙂", "🙃", "😉", "😌", "😍", "🥰", "😘", "😗", "😙", "😚",
            "😋", "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭", "🤫", "🤔",
            "🤐", "🤨", "😐", "😑", "😶", "😏", "😒", "🙄", "😬", "🤥",
            "😔", "😪", "🤤", "😴", "😷", "🤒", "🤕", "🤢", "🤮", "🤧",
            "🥵", "🥶", "🥴", "😵", "🤯", "🤠", "🥳", "🥸", "😎", "🤓",
            "🧐", "😕", "😟", "🙁", "☹️", "😮", "😯", "😲", "😳", "🥺"
        )
    }

    val businessList = remember {
        listOf(
            "💼", "📈", "📊", "🚀", "💡", "💰", "💵", "💶", "💷", "💳",
            "🏢", "🏬", "🏛️", "🤝", "🎯", "⚖️", "🏆", "🥇", "🥈", "🥉",
            "🏅", "💎", "⏳", "⌛", "💻", "📱", "🖥️", "🖨️", "📦", "📬",
            "📋", "📌", "📍", "📎", "📞", "☎️", "📧", "📨", "📩", "📤",
            "📥", "💬", "💭", "📢", "📣", "🔔", "🔕", "🔑", "🗝️", "🛡️",
            "🔍", "🔬", "⚙️", "🧰", "🧭", "🗺️", "🏷️", "🧾", "✒️", "📝"
        )
    }

    val gesturesList = remember {
        listOf(
            "👍", "👎", "👏", "🙌", "👐", "🤲", "🤝", "✌️", "🤞", "🤟",
            "🤘", "🤙", "👈", "👉", "👆", "👇", "☝️", "✋", "🤚", "🖐️",
            "🖖", "👋", "✍️", "🤳", "💪", "🦾", "🦿", "🦵", "🦶", "👂",
            "👃", "🧠", "🫀", "🫁", "🦷", "🦴", "👀", "👁️", "👅", "👄",
            "💋", "💘", "💝", "💖", "💗", "💓", "💞", "💕", "💟", "❣️",
            "💔", "❤️", "🧡", "💛", "💚", "💙", "💜", "🤎", "🖤", "🤍",
            "💯", "💢", "💥", "💫", "💦", "💨", "🕳️", "🔥", "✨", "⭐"
        )
    }

    val algeriaList = remember {
        listOf(
            "🇩🇿", "☕", "🍵", "🥖", "🥐", "🍕", "🍔", "🍟", "🥪", "🥙",
            "🧆", "🥘", "🍲", "🥗", "🍿", "🍱", "🥟", "🍤", "🧁", "🍰",
            "🎂", "🍩", "🍪", "🍫", "🍬", "🍭", "🍯", "🥛", "🧃", "🧉",
            "🌴", "☀️", "🌙", "🌟", "🕌", "🏟️", "⚽", "🚗", "✈️", "🚢",
            "🏠", "🏡", "🏘️", "⛺", "⛰️", "🏖️", "🏜️", "🏝️", "🌊", "🌾"
        )
    }

    val currentList = when (selectedCategory) {
        EmojiCategory.SMILEYS -> smileysList
        EmojiCategory.BUSINESS -> businessList
        EmojiCategory.GESTURES -> gesturesList
        EmojiCategory.ALGERIA -> algeriaList
    }

    Surface(
        color = GlassSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .height(270.dp),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header: Category Tabs + Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Category Tabs
                ScrollableTabRow(
                    selectedTabIndex = selectedCategory.ordinal,
                    edgePadding = 0.dp,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedCategory.ordinal]),
                            color = EmeraldPrimary,
                            height = 2.5.dp
                        )
                    },
                    divider = {},
                    modifier = Modifier.weight(1f)
                ) {
                    EmojiCategory.values().forEach { category ->
                        Tab(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            text = {
                                Text(
                                    text = category.title,
                                    fontSize = 12.sp,
                                    fontWeight = if (selectedCategory == category) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedCategory == category) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }

                // Action buttons: Backspace & Close
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onBackspace,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = "حذف حرف",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إغلاق لوحة الإيموجي",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

            // Emoji Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(8),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(currentList) { emoji ->
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable { onSelectEmoji(emoji) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = emoji,
                            fontSize = 22.sp
                        )
                    }
                }
            }
        }
    }
}
