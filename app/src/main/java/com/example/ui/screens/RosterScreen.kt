package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChildRecord
import com.example.data.EducationLevel
import com.example.data.VillageOption
import com.example.ui.FilterState
import com.example.ui.SortOption
import com.example.ui.UiState
import com.example.ui.components.ChildRosterCard
import com.example.ui.components.accentColor
import com.example.ui.components.containerColor
import com.example.ui.components.dialPhone
import com.example.ui.components.sendSms

@Composable
fun RosterScreen(
    rosterState: UiState<List<ChildRecord>>,
    filteredRecords: List<ChildRecord>,
    filterState: FilterState,
    isDark: Boolean,
    isBusy: Boolean,
    isCloudMode: Boolean,
    onToggleTheme: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectLevel: (EducationLevel?) -> Unit,
    onSelectVillage: (String?) -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onClearFilters: () -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (ChildRecord) -> Unit,
    onDeleteClick: (ChildRecord) -> Unit,
    onLoadSampleClick: () -> Unit,
    onGoToExcelClick: () -> Unit,
) {
    val context = LocalContext.current
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val allRecords = (rosterState as? UiState.Success)?.data.orEmpty()
    val hasActiveFilters = filterState.query.isNotBlank() ||
        filterState.level != null ||
        filterState.village != null

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Hero Banner Header
        item {
            HeroHeaderCard(
                totalCount = allRecords.size,
                filteredCount = filteredRecords.size,
                hasActiveFilters = hasActiveFilters,
                isDark = isDark,
                isCloudMode = isCloudMode,
                onToggleTheme = onToggleTheme,
                sortMenuExpanded = sortMenuExpanded,
                onSortButtonClick = { sortMenuExpanded = true },
                onSortDismiss = { sortMenuExpanded = false },
                currentSort = filterState.sort,
                onSelectSort = {
                    onSelectSort(it)
                    sortMenuExpanded = false
                },
            )
        }

        // Quick Education Level KPI Chips (clickable filters!)
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                LevelCountCard(
                    label = "Tất cả",
                    count = allRecords.size,
                    subLabel = "Hồ sơ",
                    selected = filterState.level == null,
                    accent = MaterialTheme.colorScheme.primary,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    onClick = { onSelectLevel(null) },
                )
                EducationLevel.entries.forEach { level ->
                    LevelCountCard(
                        label = level.shortName,
                        count = allRecords.count { it.levelEnum == level },
                        subLabel = level.ageRangeLabel,
                        selected = filterState.level == level,
                        accent = level.accentColor(),
                        container = level.containerColor(),
                        onClick = {
                            onSelectLevel(if (filterState.level == level) null else level)
                        },
                    )
                }
            }
        }

        // Search Bar
        item {
            OutlinedTextField(
                value = filterState.query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingIcon = {
                    if (filterState.query.isNotBlank()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input"),
            )
        }

        // Old Village Filter Chips
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                FilterChip(
                    selected = filterState.village == null,
                    onClick = { onSelectVillage(null) },
                    label = { Text(stringResource(R.string.all_villages)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier.testTag("village_filter_all"),
                )
                VillageOption.defaultVillages.forEach { village ->
                    FilterChip(
                        selected = filterState.village == village,
                        onClick = {
                            onSelectVillage(if (filterState.village == village) null else village)
                        },
                        label = { Text(village) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    )
                }
            }
        }

        // Active filter status line
        if (hasActiveFilters && rosterState is UiState.Success) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Hiển thị ${filteredRecords.size} / ${allRecords.size} em (STT tự động)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onClearFilters) {
                        Icon(
                            imageVector = Icons.Rounded.FilterAltOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Xóa bộ lọc")
                    }
                }
            }
        }

        // Content state
        when (rosterState) {
            UiState.Loading -> {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Đang tải danh sách Bản Sấm…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(20.dp),
                        ) {
                            Text(
                                text = "Không thể tải danh sách",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = rosterState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            is UiState.Success -> {
                if (allRecords.isEmpty()) {
                    item {
                        EmptyRosterCard(
                            isBusy = isBusy,
                            onAddClick = onAddClick,
                            onLoadSampleClick = onLoadSampleClick,
                            onGoToExcelClick = onGoToExcelClick,
                        )
                    }
                } else if (filteredRecords.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Không tìm thấy hồ sơ phù hợp",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Thử đổi từ khóa hoặc xóa bộ lọc khối học, thôn bản.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(onClick = onClearFilters) {
                                    Text("Xem tất cả danh sách")
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredRecords,
                        key = { index, rec -> rec.id.ifBlank { "row_$index" } },
                    ) { index, record ->
                        ChildRosterCard(
                            indexNumber = index + 1,
                            record = record,
                            onEdit = { onEditClick(record) },
                            onDelete = { onDeleteClick(record) },
                            onCall = { dialPhone(context, it) },
                            onSms = { sendSms(context, it) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroHeaderCard(
    totalCount: Int,
    filteredCount: Int,
    hasActiveFilters: Boolean,
    isDark: Boolean,
    isCloudMode: Boolean,
    onToggleTheme: () -> Unit,
    sortMenuExpanded: Boolean,
    onSortButtonClick: () -> Unit,
    onSortDismiss: () -> Unit,
    currentSort: SortOption,
    onSelectSort: (SortOption) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(156.dp)
            .clip(RoundedCornerShape(24.dp)),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_bansam_1797733153438),
            contentDescription = stringResource(R.string.cd_hero_banner),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xD90E3B2B),
                            Color(0x99134D38),
                            Color(0x331B6B4F),
                        )
                    )
                )
        )

        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f),
                    ) {
                        Text(
                            text = "BẢN SẤM",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.26f),
                    ) {
                        Text(
                            text = if (isCloudMode) "Đám mây" else "Lưu trên máy",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(
                            onClick = onSortButtonClick,
                            modifier = Modifier.testTag("sort_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sort,
                                contentDescription = "Sắp xếp danh sách",
                                tint = Color.White,
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = onSortDismiss,
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (option == currentSort) "✓ ${option.label}" else option.label,
                                            fontWeight = if (option == currentSort) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = { onSelectSort(option) },
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("theme_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = stringResource(R.string.cd_toggle_theme),
                            tint = Color.White,
                        )
                    }
                }
            }

            Column {
                Text(
                    text = "Quản lý dữ liệu thiếu niên nhi đồng",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                )
                Text(
                    text = if (hasActiveFilters) {
                        "$filteredCount / $totalCount em đang hiển thị • STT tự động"
                    } else {
                        "$totalCount em đang quản lý • Sắp xếp: ${currentSort.label}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.92f),
                )
            }
        }
    }
}

@Composable
private fun LevelCountCard(
    label: String,
    count: Int,
    subLabel: String,
    selected: Boolean,
    accent: Color,
    container: Color,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accent else container.copy(alpha = 0.72f),
        tonalElevation = if (selected) 3.dp else 0.dp,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("level_chip_$label"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = if (selected) Color.White else accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) Color.White.copy(alpha = 0.86f) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyRosterCard(
    isBusy: Boolean,
    onAddClick: () -> Unit,
    onLoadSampleClick: () -> Unit,
    onGoToExcelClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Danh sách Bản Sấm chưa có dữ liệu",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Bạn có thể thêm từng em mới, nạp nhanh 8 hồ sơ mẫu minh họa (đủ 4 thôn & 4 khối học), hoặc nhập từ file Excel.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onAddClick,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("empty_add_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Thêm thiếu niên / nhi đồng")
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onLoadSampleClick,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("empty_load_sample_button"),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Thêm dữ liệu mẫu Bản Sấm (8 em)")
            }
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = onGoToExcelClick,
                modifier = Modifier.height(48.dp),
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Nhập từ file Excel / CSV")
            }
        }
    }
}
