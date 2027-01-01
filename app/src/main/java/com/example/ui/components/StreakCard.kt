package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Album
import com.example.data.model.FLAME_TIERS
import com.example.data.model.StreakState
import com.example.data.model.flameTierForCount
import com.example.data.model.nextFlameTierForCount
import com.example.data.util.StreakMood
import com.example.data.util.countdownToMidnight
import com.example.data.util.evaluateStreak
import com.example.ui.theme.CreamSoft
import com.example.ui.theme.Ink
import com.example.ui.theme.InkMuted
import com.example.ui.theme.Ivory
import com.example.ui.theme.PaperLine
import kotlinx.coroutines.delay

@Composable
fun StreakCard(
    album: Album,
    streakState: StreakState?,
    modifier: Modifier = Modifier,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showEvolution by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val eval = remember(streakState, album.isPartnerJoined, nowMillis / 60_000L) {
        evaluateStreak(streakState, album.isPartnerJoined, nowMillis)
    }
    val tier = remember(eval.activeCount) { flameTierForCount(eval.activeCount) }
    val nextTier = remember(eval.activeCount) { nextFlameTierForCount(eval.activeCount) }
    val isLit = eval.mood == StreakMood.COMPLETED || eval.mood == StreakMood.HALF_LIT
    val isDying = eval.mood == StreakMood.AT_RISK

    val headline = when (eval.mood) {
        StreakMood.WAITING_JOIN -> "Menunggu pasangan bergabung"
        StreakMood.COMPLETED -> "Api streak menyala hari ini!"
        StreakMood.AT_RISK -> "Hampir padam — unggah foto hari ini"
        StreakMood.HALF_LIT -> "1 dari 2 sudah unggah hari ini"
        StreakMood.BROKEN -> "Nyalakan api streak berdua"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("streak_card"),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, tier.cardBorder),
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(listOf(tier.cardStart, Ivory, tier.cardEnd))
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header row: flame badge + title/count + evolution toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    modifier = Modifier.size(62.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.2.dp, tier.badgeBorder),
                ) {
                    Box(
                        modifier = Modifier.background(
                            Brush.linearGradient(listOf(tier.badgeStart, tier.badgeEnd))
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        FlameArt(
                            tier = tier,
                            isLit = isLit || isDying,
                            isDying = isDying,
                            size = 50.dp,
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${eval.activeCount}",
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                            color = tier.accentColor,
                        )
                        Text(
                            text = "hari streak",
                            style = MaterialTheme.typography.titleSmall,
                            color = Ink,
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = tier.chipBg,
                            border = BorderStroke(1.dp, tier.chipBorder),
                        ) {
                            Text(
                                text = tier.name,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tier.chipText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = InkMuted,
                    )
                    if (isDying) {
                        Text(
                            text = "Sisa waktu hari ini: ${countdownToMidnight(nowMillis)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFFC2410C),
                        )
                    } else if (eval.longest > 0) {
                        Text(
                            text = "Rekor terpanjang: ${eval.longest} hari",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                }
            }

            // Partner status chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PartnerStreakChip(
                    name = album.ownerNickname,
                    done = eval.ownerDoneToday,
                    tier = tier,
                    modifier = Modifier.weight(1f),
                )
                PartnerStreakChip(
                    name = if (album.isPartnerJoined) album.partnerNickname else "${album.partnerNickname} (belum gabung)",
                    done = eval.partnerDoneToday,
                    tier = tier,
                    modifier = Modifier.weight(1f),
                )
            }

            // 7-day history pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                eval.last7Days.forEach { day ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(34.dp),
                            shape = CircleShape,
                            color = when {
                                day.completed -> tier.badgeStart
                                day.isToday -> CreamSoft
                                else -> Ivory.copy(alpha = 0.7f)
                            },
                            border = BorderStroke(
                                width = if (day.isToday) 1.6.dp else 1.dp,
                                color = when {
                                    day.completed -> tier.badgeBorder
                                    day.isToday -> tier.accentColor.copy(alpha = 0.6f)
                                    else -> PaperLine
                                },
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (day.completed) {
                                    FlameArt(tier = tier, isLit = true, size = 22.dp)
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(PaperLine, CircleShape)
                                    )
                                }
                            }
                        }
                        Text(
                            text = day.dayLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (day.isToday) tier.accentColor else InkMuted,
                        )
                    }
                }
            }

            // Next milestone progress
            if (nextTier != null) {
                val range = (nextTier.minDays - tier.minDays).coerceAtLeast(1)
                val progress = ((eval.activeCount - tier.minDays).toFloat() / range.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Evolusi berikutnya: ${nextTier.name}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = InkMuted,
                        )
                        Text(
                            text = "${eval.activeCount}/${nextTier.minDays} hari",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tier.accentColor,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = tier.accentColor,
                        trackColor = Color.White.copy(alpha = 0.8f),
                    )
                }
            }

            // Expandable 7-tier preview toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showEvolution = !showEvolution }
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .testTag("streak_evolution_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = tier.accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Lihat semua 7 evolusi api",
                        style = MaterialTheme.typography.labelMedium,
                        color = tier.accentColor,
                    )
                }
                Icon(
                    imageVector = if (showEvolution) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (showEvolution) "Tutup daftar evolusi" else "Buka daftar evolusi",
                    tint = tier.accentColor,
                )
            }

            AnimatedVisibility(visible = showEvolution) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(FLAME_TIERS, key = { it.id }) { item ->
                        val unlocked = eval.activeCount >= item.minDays || eval.longest >= item.minDays
                        Surface(
                            modifier = Modifier.width(82.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = if (unlocked) item.cardStart else Ivory.copy(alpha = 0.6f),
                            border = BorderStroke(
                                width = if (item.id == tier.id) 1.8.dp else 1.dp,
                                color = if (item.id == tier.id) item.accentColor else PaperLine,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                FlameArt(tier = item, isLit = true, size = 34.dp)
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (unlocked) item.accentColor else InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${item.label} hari",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartnerStreakChip(
    name: String,
    done: Boolean,
    tier: com.example.data.model.FlameTier,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (done) tier.chipBg else Ivory.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, if (done) tier.chipBorder else PaperLine),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (done) "Sudah unggah" else "Belum unggah",
                tint = if (done) tier.accentColor else InkMuted.copy(alpha = 0.5f),
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                color = if (done) tier.chipText else InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
