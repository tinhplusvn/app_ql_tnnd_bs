package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.excel.ColumnDescriptor
import com.example.excel.ExcelImporter
import com.example.excel.ImportField
import com.example.excel.ImportMappingConfig
import com.example.excel.ImportPreview
import com.example.excel.ParsedWorkbook

@Composable
fun ExcelMappingCard(
    workbook: ParsedWorkbook,
    config: ImportMappingConfig,
    preview: ImportPreview,
    isBusy: Boolean,
    onConfigChange: (ImportMappingConfig) -> Unit,
    onCancel: () -> Unit,
    onConfirmAppend: () -> Unit,
    onConfirmReplace: () -> Unit,
) {
    val activeSheet = workbook.sheets.getOrNull(config.sheetIndex) ?: return
    val columns = remember(activeSheet, config.headerRowIndex, config.mergeTwoHeaderRows) {
        ExcelImporter.describeColumns(activeSheet, config.headerRowIndex, config.mergeTwoHeaderRows)
    }
    var expandAllFields by remember { mutableStateOf(true) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Ghép cột theo file của bạn",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${workbook.fileName} (${workbook.fileFormat}) • ${activeSheet.rows.size} dòng dữ liệu",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onCancel) {
                    Icon(Icons.Rounded.Close, contentDescription = "Đóng")
                }
            }

            // Sheet Picker (if multiple sheets exist)
            if (workbook.sheets.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Chọn trang tính (Sheet):",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        workbook.sheets.forEachIndexed { idx, sheet ->
                            FilterChip(
                                selected = config.sheetIndex == idx,
                                onClick = {
                                    val suggested = ExcelImporter.suggestMappingConfig(workbook, idx)
                                    onConfigChange(suggested)
                                },
                                label = { Text("${sheet.name} (${sheet.rows.size})") },
                            )
                        }
                    }
                }
            }

            // Header Row Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Dòng tiêu đề cột trong file:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    val maxHeaderCandidate = minOf(10, activeSheet.rows.size)
                    for (idx in 0 until maxHeaderCandidate) {
                        val origNum = activeSheet.originalRowNumbers.getOrNull(idx) ?: (idx + 1)
                        FilterChip(
                            selected = config.headerRowIndex == idx,
                            onClick = {
                                val nextMerge = if (idx == 0) false else config.mergeTwoHeaderRows
                                onConfigChange(
                                    config.copy(
                                        headerRowIndex = idx,
                                        mergeTwoHeaderRows = nextMerge,
                                        fieldMapping = autoMapForRow(activeSheet, idx, nextMerge),
                                    )
                                )
                            },
                            label = { Text("Dòng $origNum") },
                        )
                    }
                }

                // Preview of the selected header row
                val rawHeaderPreview = activeSheet.rows.getOrNull(config.headerRowIndex)
                    ?.filter { it.isNotBlank() }
                    ?.take(6)
                    ?.joinToString(" | ")
                    .orEmpty()
                if (rawHeaderPreview.isNotBlank()) {
                    Text(
                        text = "Tiêu đề đọc được: $rawHeaderPreview",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Merge 2 header rows toggle + Keep extra columns toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    if (config.headerRowIndex > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Gộp 2 dòng tiêu đề liên tiếp",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = config.mergeTwoHeaderRows,
                                onCheckedChange = { merge ->
                                    onConfigChange(
                                        config.copy(
                                            mergeTwoHeaderRows = merge,
                                            fieldMapping = autoMapForRow(activeSheet, config.headerRowIndex, merge),
                                        )
                                    )
                                },
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Lưu các cột phụ không ghép vào Ghi chú",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = config.keepExtraColumnsInNotes,
                            onCheckedChange = { keep ->
                                onConfigChange(config.copy(keepExtraColumnsInNotes = keep))
                            },
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Field-to-column mapping dropdowns
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Ánh xạ cột (${config.fieldMapping.size}/${ImportField.entries.size} trường)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = if (expandAllFields) "Thu gọn" else "Mở rộng",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expandAllFields = !expandAllFields }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            if (expandAllFields) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImportField.entries.forEach { field ->
                        FieldMappingRow(
                            field = field,
                            selectedColIndex = config.fieldMapping[field],
                            columns = columns,
                            onSelectCol = { newColIdx ->
                                val nextMap = config.fieldMapping.toMutableMap()
                                if (newColIdx == null) {
                                    nextMap.remove(field)
                                } else {
                                    nextMap[field] = newColIdx
                                }
                                onConfigChange(config.copy(fieldMapping = nextMap))
                            },
                        )
                    }
                }
            }

            if (preview.extraColumnNames.isNotEmpty() && config.keepExtraColumnsInNotes) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Cột phụ sẽ tự giữ lại trong Ghi chú: ${preview.extraColumnNames.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Live Preview Table
            if (preview.errorMessage != null && preview.records.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = preview.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Xem trước: ${preview.records.size} hồ sơ hợp lệ (bỏ qua ${preview.skippedRows} dòng)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                // Horizontal scrollable mini table
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp))
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                    ) {
                        PreviewCell("STT", 42.dp, bold = true)
                        PreviewCell("Họ và tên", 140.dp, bold = true)
                        PreviewCell("Ngày sinh", 92.dp, bold = true)
                        PreviewCell("Khối", 80.dp, bold = true)
                        PreviewCell("Lớp", 68.dp, bold = true)
                        PreviewCell("Bố", 120.dp, bold = true)
                        PreviewCell("Mẹ", 120.dp, bold = true)
                        PreviewCell("SĐT", 104.dp, bold = true)
                        PreviewCell("Thôn cũ", 104.dp, bold = true)
                        PreviewCell("Địa chỉ", 130.dp, bold = true)
                        PreviewCell("Ghi chú / Cột phụ", 160.dp, bold = true)
                    }

                    preview.records.take(5).forEachIndexed { idx, rec ->
                        Row(
                            modifier = Modifier
                                .padding(vertical = 6.dp, horizontal = 8.dp),
                        ) {
                            PreviewCell("${idx + 1}", 42.dp)
                            PreviewCell(rec.fullName, 140.dp, bold = true)
                            PreviewCell(rec.birthDateDisplay.ifBlank { "—" }, 92.dp)
                            PreviewCell(rec.levelEnum.shortName, 80.dp)
                            PreviewCell(rec.className.ifBlank { "—" }, 68.dp)
                            PreviewCell(rec.fatherName.ifBlank { "—" }, 120.dp)
                            PreviewCell(rec.motherName.ifBlank { "—" }, 120.dp)
                            PreviewCell(rec.parentPhone.ifBlank { "—" }, 104.dp)
                            PreviewCell(rec.oldVillage.ifBlank { "—" }, 104.dp)
                            PreviewCell(rec.currentAddress.ifBlank { "—" }, 130.dp)
                            PreviewCell(rec.notes.ifBlank { "—" }, 160.dp)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    }
                }

                if (preview.records.size > 5) {
                    Text(
                        text = "… và ${preview.records.size - 5} hồ sơ tiếp theo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Button(
                    onClick = onConfirmAppend,
                    enabled = !isBusy && preview.records.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_import_append_button"),
                ) {
                    Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Thêm nối tiếp (${preview.records.size} em)")
                }

                OutlinedButton(
                    onClick = onConfirmReplace,
                    enabled = !isBusy && preview.records.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_import_replace_button"),
                ) {
                    Text("Thay thế toàn bộ danh sách hiện tại")
                }
            }
        }
    }
}

@Composable
private fun FieldMappingRow(
    field: ImportField,
    selectedColIndex: Int?,
    columns: List<ColumnDescriptor>,
    onSelectCol: (Int?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedCol = columns.firstOrNull { it.index == selectedColIndex }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = field.label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (field.required) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (field.required && selectedCol == null) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.weight(0.42f),
        )

        Box(modifier = Modifier.weight(0.58f)) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selectedCol != null) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (field.required && selectedCol == null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = true },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 10.dp),
                ) {
                    Text(
                        text = if (selectedCol != null) {
                            "${selectedCol.letter}: ${selectedCol.headerLabel}"
                        } else {
                            "— Bỏ qua —"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selectedCol != null) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "Chọn cột Excel",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("— Bỏ qua —") },
                    onClick = {
                        expanded = false
                        onSelectCol(null)
                    },
                )
                columns.forEach { col ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = "Cột ${col.letter}: ${col.headerLabel}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                )
                                if (col.sampleValue.isNotBlank()) {
                                    Text(
                                        text = "VD: ${col.sampleValue}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelectCol(col.index)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    bold: Boolean = false,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(end = 8.dp),
    )
}

private fun autoMapForRow(
    sheet: com.example.excel.ParsedSheet,
    headerRowIndex: Int,
    mergeTwoRows: Boolean,
): Map<ImportField, Int> = ExcelImporter.suggestMappingForRow(sheet, headerRowIndex, mergeTwoRows)
