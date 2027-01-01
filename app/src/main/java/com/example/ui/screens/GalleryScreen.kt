package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Album
import com.example.data.model.Memory
import com.example.data.model.StreakState
import com.example.data.util.computeAnniversaryStats
import com.example.ui.components.AmbientBackground
import com.example.ui.components.LiveClockChip
import com.example.ui.components.OfflineBanner
import com.example.ui.components.PolaroidCard
import com.example.ui.components.StreakCard
import com.example.ui.components.TimelineFilterCard
import com.example.ui.components.WashiTape
import com.example.ui.theme.BgThemePreset
import com.example.ui.theme.CaveatFont
import com.example.ui.theme.CreamSoft
import com.example.ui.theme.Ink
import com.example.ui.theme.InkMuted
import com.example.ui.theme.Ivory
import com.example.ui.theme.PaperLine
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseBrand
import com.example.ui.theme.RoseDeep
import com.example.ui.theme.RoseSoft
import com.example.ui.viewmodel.FilterState

@Composable
fun GalleryScreen(
    album: Album,
    memories: List<Memory>,
    filteredMemories: List<Memory>,
    streakState: StreakState?,
    filterState: FilterState,
    availableYears: List<Int>,
    bgTheme: BgThemePreset,
    isOnline: Boolean,
    onYearChange: (Int?) -> Unit,
    onMonthChange: (Int?) -> Unit,
    onToggleOnlyFavorites: () -> Unit,
    onResetFilters: () -> Unit,
    onLoadMore: () -> Unit,
    onMemoryClick: (Memory) -> Unit,
    onToggleFavorite: (Memory) -> Unit,
    onOpenUpload: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenShareAlbum: () -> Unit,
    onOpenChangePin: () -> Unit,
    onLockGallery: () -> Unit,
    onOpenAlbumSwitcher: () -> Unit,
) {
    val favoriteCount = remember(memories) { memories.count { it.favorite } }
    val visibleMemories = remember(filteredMemories, filterState.visibleCount) {
        filteredMemories.take(filterState.visibleCount)
    }
    val hasMore = filteredMemories.size > visibleMemories.size
    val anniversary = remember(album.anniversaryDate) { computeAnniversaryStats(album.anniversaryDate) }

    AmbientBackground(preset = bgTheme) {
        Scaffold(
            containerColor = Color.Transparent,
            modifier = Modifier.safeDrawingPadding(),
            floatingActionButton = {
                FloatingActionButton(
                    onClick = onOpenUpload,
                    containerColor = RoseBrand,
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier.testTag("fab_add_memory"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Tambah foto kenangan",
                        modifier = Modifier.size(28.dp),
                    )
                }
            },
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                val columns = when {
                    maxWidth >= 900.dp -> 4
                    maxWidth >= 600.dp -> 3
                    else -> 2
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 10.dp,
                        bottom = 96.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .widthIn(max = 1040.dp)
                        .fillMaxSize(),
                ) {
                    // Top action bar
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Ivory.copy(alpha = 0.90f),
                            border = BorderStroke(1.dp, PaperLine),
                            shadowElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 6.dp),
                                ) {
                                    Surface(
                                        modifier = Modifier.size(32.dp),
                                        shape = CircleShape,
                                        color = RoseSoft,
                                        border = BorderStroke(1.dp, RoseBorder),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Favorite,
                                                contentDescription = null,
                                                tint = RoseBrand,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = album.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = onOpenThemePicker,
                                        modifier = Modifier.testTag("topbar_theme_button"),
                                    ) {
                                        Icon(Icons.Rounded.Palette, contentDescription = "Warna latar", tint = RoseDeep)
                                    }
                                    IconButton(
                                        onClick = onOpenShareAlbum,
                                        modifier = Modifier.testTag("topbar_share_button"),
                                    ) {
                                        Icon(Icons.Rounded.PersonAdd, contentDescription = "Album & pasangan", tint = RoseDeep)
                                    }
                                    IconButton(
                                        onClick = onOpenChangePin,
                                        modifier = Modifier.testTag("topbar_pin_button"),
                                    ) {
                                        Icon(Icons.Rounded.Key, contentDescription = "Keamanan PIN", tint = InkMuted)
                                    }
                                    IconButton(
                                        onClick = onLockGallery,
                                        modifier = Modifier.testTag("topbar_lock_button"),
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = "Kunci galeri", tint = InkMuted)
                                    }
                                }
                            }
                        }
                    }

                    // Offline notice
                    if (!isOnline) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            OfflineBanner()
                        }
                    }

                    // Hero Anniversary Card
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(contentAlignment = Alignment.TopCenter) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = Ivory.copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, PaperLine),
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = album.ownerNickname,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = Ink,
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Favorite,
                                            contentDescription = null,
                                            tint = RoseBrand,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = album.partnerNickname,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = Ink,
                                        )
                                    }

                                    Text(
                                        text = anniversary.durationText,
                                        fontFamily = CaveatFont,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = RoseDeep,
                                        textAlign = TextAlign.Center,
                                    )

                                    LiveClockChip()

                                    TextButton(
                                        onClick = onOpenAlbumSwitcher,
                                        modifier = Modifier.testTag("hero_switch_album_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = null,
                                            tint = RoseBrand,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(
                                            text = "Ganti / buat album",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RoseBrand,
                                        )
                                    }

                                    // 3 Stat boxes
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        HeroStatBox(
                                            title = "Hari bersama",
                                            value = "${anniversary.totalDays}",
                                            sub = "Sejak ${anniversary.formattedStartDate}",
                                            modifier = Modifier.weight(1f),
                                        )
                                        HeroStatBox(
                                            title = "Kenangan",
                                            value = "${memories.size}",
                                            sub = "$favoriteCount favorit",
                                            modifier = Modifier.weight(1f),
                                        )
                                        HeroStatBox(
                                            title = "Anniv. ke-${anniversary.nextAnniversaryNumber}",
                                            value = if (anniversary.isTodayAnniversary) "Hari ini!" else "${anniversary.daysUntilNext}",
                                            sub = if (anniversary.isTodayAnniversary) "Selamat!" else "hari lagi",
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                            WashiTape(width = 78.dp, height = 17.dp, rotationDegrees = -2.2f)
                        }
                    }

                    // Streak Card
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        StreakCard(album = album, streakState = streakState)
                    }

                    // Timeline Filter Card
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        TimelineFilterCard(
                            availableYears = availableYears,
                            selectedYear = filterState.selectedYear,
                            selectedMonth = filterState.selectedMonth,
                            onlyFavorites = filterState.onlyFavorites,
                            favoriteCount = favoriteCount,
                            onYearChange = onYearChange,
                            onMonthChange = onMonthChange,
                            onToggleFavorites = onToggleOnlyFavorites,
                        )
                    }

                    // Polaroid Grid or Empty state
                    if (visibleMemories.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Ivory.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, PaperLine),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 34.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = if (filterState.onlyFavorites) Icons.Rounded.Favorite else Icons.Rounded.PhotoLibrary,
                                        contentDescription = null,
                                        tint = RoseBrand.copy(alpha = 0.65f),
                                        modifier = Modifier.size(40.dp),
                                    )
                                    Text(
                                        text = when {
                                            memories.isEmpty() -> "Belum ada foto kenangan"
                                            filterState.onlyFavorites -> "Belum ada kenangan favorit"
                                            else -> "Tidak ada foto di filter ini"
                                        },
                                        fontFamily = CaveatFont,
                                        fontSize = 26.sp,
                                        color = Ink,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = when {
                                            memories.isEmpty() -> "Ketuk tombol + di kanan bawah untuk mengunggah foto pertama kalian."
                                            filterState.onlyFavorites -> "Ketuk ikon hati di kartu foto untuk menandai momen terbaik."
                                            else -> "Coba pilih bulan atau tahun lain, atau tampilkan semua kenangan."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkMuted,
                                        textAlign = TextAlign.Center,
                                    )
                                    if (memories.isEmpty()) {
                                        Button(
                                            onClick = onOpenUpload,
                                            colors = ButtonDefaults.buttonColors(containerColor = RoseBrand),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.padding(top = 4.dp),
                                        ) {
                                            Text("Tambah Kenangan Pertama")
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = onResetFilters,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.padding(top = 4.dp),
                                        ) {
                                            Text("Tampilkan Semua")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = visibleMemories,
                            key = { _, item -> item.id },
                        ) { index, memory ->
                            PolaroidCard(
                                memory = memory,
                                index = index,
                                onClick = { onMemoryClick(memory) },
                                onToggleFavorite = { onToggleFavorite(memory) },
                            )
                        }

                        if (hasMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    OutlinedButton(
                                        onClick = onLoadMore,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, RoseBorder),
                                        modifier = Modifier.testTag("load_more_memories_button"),
                                    ) {
                                        Text(
                                            text = "Muat lebih banyak (${filteredMemories.size - visibleMemories.size} lagi)",
                                            color = RoseDeep,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatBox(
    title: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CreamSoft.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, PaperLine),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Ink,
                maxLines = 1,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
