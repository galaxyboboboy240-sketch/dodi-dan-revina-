package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.INDONESIAN_MONTHS
import com.example.ui.theme.CreamSoft
import com.example.ui.theme.Ink
import com.example.ui.theme.InkMuted
import com.example.ui.theme.Ivory
import com.example.ui.theme.PaperLine
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseBrand
import com.example.ui.theme.RoseDeep
import com.example.ui.theme.RoseSoft

@Composable
fun TimelineFilterCard(
    availableYears: List<Int>,
    selectedYear: Int?,
    selectedMonth: Int?,
    onlyFavorites: Boolean,
    favoriteCount: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onYearChange: (Int?) -> Unit,
    onMonthChange: (Int?) -> Unit,
    onToggleFavorites: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("timeline_filter_card"),
        shape = RoundedCornerShape(18.dp),
        color = Ivory.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, PaperLine),
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Real-time search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "Cari judul, cerita, atau pengunggah...",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = RoseDeep,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.testTag("gallery_search_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hapus pencarian",
                                tint = InkMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else null,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = Ink),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CreamSoft.copy(alpha = 0.6f),
                    unfocusedContainerColor = CreamSoft.copy(alpha = 0.45f),
                    focusedBorderColor = RoseBrand,
                    unfocusedBorderColor = PaperLine,
                    cursorColor = RoseBrand,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gallery_search_input"),
            )

            // Year row + Favorites toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "TAHUN",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = InkMuted,
                    modifier = Modifier.width(44.dp),
                )
                FilterChipPill(
                    label = "Semua",
                    selected = selectedYear == null,
                    selectedBg = Ink,
                    selectedFg = Ivory,
                    onClick = { onYearChange(null) },
                    testTag = "filter_year_all",
                )
                availableYears.forEach { year ->
                    FilterChipPill(
                        label = year.toString(),
                        selected = selectedYear == year,
                        selectedBg = Ink,
                        selectedFg = Ivory,
                        onClick = { onYearChange(year) },
                        testTag = "filter_year_$year",
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    onClick = onToggleFavorites,
                    shape = RoundedCornerShape(50),
                    color = if (onlyFavorites) RoseBrand else RoseSoft,
                    border = BorderStroke(1.dp, if (onlyFavorites) RoseBrand else RoseBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("filter_favorites_toggle"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = if (onlyFavorites) Color.White else RoseBrand,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (favoriteCount > 0) "Favorit ($favoriteCount)" else "Favorit",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (onlyFavorites) Color.White else RoseDeep,
                        )
                    }
                }
            }

            HorizontalDivider(color = PaperLine.copy(alpha = 0.65f))

            // Month row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "BULAN",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = InkMuted,
                    modifier = Modifier.width(44.dp),
                )
                FilterChipPill(
                    label = "Semua",
                    selected = selectedMonth == null,
                    selectedBg = RoseBrand,
                    selectedFg = Color.White,
                    onClick = { onMonthChange(null) },
                    testTag = "filter_month_all",
                )
                INDONESIAN_MONTHS.forEach { month ->
                    FilterChipPill(
                        label = month.label,
                        selected = selectedMonth == month.value,
                        selectedBg = RoseBrand,
                        selectedFg = Color.White,
                        onClick = { onMonthChange(month.value) },
                        testTag = "filter_month_${month.value}",
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    selectedBg: Color,
    selectedFg: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) selectedBg else CreamSoft.copy(alpha = 0.85f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = if (selected) selectedFg else InkMuted,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}
