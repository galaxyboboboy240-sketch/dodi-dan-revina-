package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.model.SpecialDate
import com.example.data.model.StreakState
import com.example.data.util.computeAnniversaryStats
import com.example.ui.components.AmbientBackground
import com.example.ui.components.LiveClockChip
import com.example.ui.components.OfflineBanner
import com.example.ui.components.OnThisDayCard
import com.example.ui.components.PolaroidCard
import com.example.ui.components.SpecialDatesStrip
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GalleryScreen(
    album: Album,
    memories: List<Memory>,
    filteredMemories: List<Memory>,
    onThisDayMemories: List<Memory>,
    specialDates: List<SpecialDate>,
    streakState: StreakState?,
    filterState: FilterState,
    availableYears: List<Int>,
    bgTheme: BgThemePreset,
    isOnline: Boolean,
    onSearchQueryChange: (String) -> Unit,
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
    onOpenSpecialDates: () -> Unit,
    onOpenReminderSettings: () -> Unit,
    onLockGallery: () -> Unit,
    onOpenAlbumSwitcher: () -> Unit,
    onStartSlideshow: () -> Unit,
    animationsEnabled: Boolean = true,
    reminderEnabled: Boolean = false,
    reminderTimeText: String = "",
    applyBottomInset: Boolean = true,
) {
    val favoriteCount = remember(memories) { memories.count { it.favorite } }
    val visibleMemories = remember(filteredMemories, filterState.visibleCount) {
        filteredMemories.take(filterState.visibleCount)
    }
    val hasMore = filteredMemories.size > visibleMemories.size
    val anniversary = remember(album.anniversaryDate) { computeAnniversaryStats(album.anniversaryDate) }
    var showTopMenu by remember { mutableStateOf(false) }

    AmbientBackground(
        preset = bgTheme,
        animateParticles = animationsEnabled,
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            modifier = if (applyBottomInset) {
                Modifier.safeDrawingPadding()
            } else {
                Modifier
                    .statusBarsPadding()
                    .displayCutoutPadding()
            },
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
                    verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                        onClick = onLockGallery,
                                        modifier = Modifier.testTag("topbar_lock_button"),
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = "Kunci galeri", tint = InkMuted)
                                    }
                                    Box {
                                        IconButton(
                                            onClick = { showTopMenu = true },
                                            modifier = Modifier.testTag("topbar_more_button"),
                                        ) {
                                            Icon(Icons.Rounded.MoreVert, contentDescription = "Menu lainnya", tint = RoseDeep)
                                        }
                                        DropdownMenu(
                                            expanded = showTopMenu,
                                            onDismissRequest = { showTopMenu = false },
                                            containerColor = Ivory,
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Album & pasangan", color = Ink) },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = RoseDeep)
                                                },
                                                onClick = {
                                                    showTopMenu = false
                                                    onOpenShareAlbum()
                                                },
                                                modifier = Modifier.testTag("topbar_share_button"),
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Tanggal spesial", color = Ink) },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.Event, contentDescription = null, tint = RoseDeep)
                                                },
                                                onClick = {
                                                    showTopMenu = false
                                                    onOpenSpecialDates()
                                                },
                                                modifier = Modifier.testTag("topbar_special_dates_button"),
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Pengingat & sidik jari", color = Ink) },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = RoseDeep)
                                                },
                                                onClick = {
                                                    showTopMenu = false
                                                    onOpenReminderSettings()
                                                },
                                                modifier = Modifier.testTag("topbar_reminder_button"),
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Warna latar", color = Ink) },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = RoseDeep)
                                                },
                                                onClick = {
                                                    showTopMenu = false
                                                    onOpenThemePicker()
                                                },
                                                modifier = Modifier.testTag("topbar_theme_button"),
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Keamanan PIN", color = Ink) },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.Key, contentDescription = null, tint = InkMuted)
                                                },
                                                onClick = {
                                                    showTopMenu = false
                                                    onOpenChangePin()
                                                },
                                                modifier = Modifier.testTag("topbar_pin_button"),
                                            )
                                        }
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
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = album.ownerNickname,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = Ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Favorite,
                                            contentDescription = null,
                                            tint = RoseBrand,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = album.partnerNickname,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = Ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    Text(
                                        text = anniversary.durationText,
                                        fontFamily = CaveatFont,
                                        fontSize = 23.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = RoseDeep,
                                        textAlign = TextAlign.Center,
                                    )

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        itemVerticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LiveClockChip(isActive = animationsEnabled)
                                        TextButton(
                                            onClick = onOpenAlbumSwitcher,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("hero_switch_album_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapHoriz,
                                                contentDescription = null,
                                                tint = RoseBrand,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Spacer(modifier = Modifier.size(3.dp))
                                            Text(
                                                text = "Ganti album",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = RoseBrand,
                                            )
                                        }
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
                        StreakCard(
                            album = album,
                            streakState = streakState,
                            animateFlame = animationsEnabled,
                            reminderEnabled = reminderEnabled,
                            reminderTimeText = reminderTimeText,
                            onOpenReminder = onOpenReminderSettings,
                        )
                    }

                    // Couple Special Dates Countdown Strip
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SpecialDatesStrip(
                            specialDates = specialDates,
                            onManageClick = onOpenSpecialDates,
                        )
                    }

                    // "Hari Ini di Tahun Lalu" Flashback Card
                    if (onThisDayMemories.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            OnThisDayCard(
                                memories = onThisDayMemories,
                                onMemoryClick = onMemoryClick,
                            )
                        }
                    }

                    // Timeline Filter Card
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        TimelineFilterCard(
                            availableYears = availableYears,
                            selectedYear = filterState.selectedYear,
                            selectedMonth = filterState.selectedMonth,
                            onlyFavorites = filterState.onlyFavorites,
                            favoriteCount = favoriteCount,
                            searchQuery = filterState.searchQuery,
                            onSearchQueryChange = onSearchQueryChange,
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
                                            filterState.searchQuery.isNotBlank() -> "Tidak ada foto yang cocok dengan pencarian"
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
                                            filterState.searchQuery.isNotBlank() -> "Coba kata kunci lain atau hapus pencarian untuk melihat semua momen."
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
                        // Compact gallery count + Slideshow trigger bar
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${filteredMemories.size} kenangan",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = InkMuted,
                                )
                                Surface(
                                    onClick = onStartSlideshow,
                                    shape = RoundedCornerShape(50),
                                    color = Ivory.copy(alpha = 0.94f),
                                    border = BorderStroke(1.dp, RoseBorder),
                                    shadowElevation = 1.dp,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("gallery_slideshow_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Slideshow,
                                            contentDescription = null,
                                            tint = RoseBrand,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Slideshow",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = RoseDeep,
                                        )
                                    }
                                }
                            }
                        }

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
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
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
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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
