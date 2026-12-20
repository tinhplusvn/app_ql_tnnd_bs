package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.ChildRecord
import com.example.excel.ExcelImporter
import com.example.excel.ImportMappingConfig
import com.example.excel.ImportPreview
import com.example.excel.ParsedWorkbook
import com.example.excel.XlsxWriter
import com.example.ui.components.ExcelMappingCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExcelScreen(
    allRecords: List<ChildRecord>,
    filteredRecords: List<ChildRecord>,
    parsedWorkbook: ParsedWorkbook?,
    mappingConfig: ImportMappingConfig?,
    importPreview: ImportPreview?,
    isBusy: Boolean,
    onSetParsedWorkbook: (ParsedWorkbook?) -> Unit,
    onUpdateMappingConfig: (ImportMappingConfig) -> Unit,
    onClearImport: () -> Unit,
    onConfirmImport: (replaceExisting: Boolean) -> Unit,
    onLoadSampleData: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportFilteredOnly by remember { mutableStateOf(false) }
    var isWorkingLocally by remember { mutableStateOf(false) }

    val targetExportList = if (exportFilteredOnly) filteredRecords else allRecords
    val dateStamp = remember { SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date()) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isWorkingLocally = true
            try {
                withContext(Dispatchers.IO) {
                    val bytes = XlsxWriter.exportRoster(targetExportList)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: error("Không thể mở file đích.")
                }
                onMessage("Đã xuất ${targetExportList.size} hồ sơ ra file Excel (.xlsx).")
            } catch (e: Exception) {
                onMessage("Lỗi xuất Excel: ${e.localizedMessage ?: "Không xác định"}")
            } finally {
                isWorkingLocally = false
            }
        }
    }

    val templateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isWorkingLocally = true
            try {
                withContext(Dispatchers.IO) {
                    val bytes = XlsxWriter.exportTemplate()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: error("Không thể lưu file mẫu.")
                }
                onMessage("Đã lưu file Excel mẫu chuẩn (BanSam_Mau.xlsx).")
            } catch (e: Exception) {
                onMessage("Lỗi lưu file mẫu: ${e.localizedMessage ?: "Không xác định"}")
            } finally {
                isWorkingLocally = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isWorkingLocally = true
            try {
                val workbook = withContext(Dispatchers.IO) {
                    val fileName = resolveDisplayName(context, uri)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        ExcelImporter.parseWorkbook(input, fileName)
                    } ?: ParsedWorkbook(fileName, "Lỗi", emptyList(), "Không thể mở file đã chọn.")
                }
                if (workbook.sheets.isEmpty()) {
                    onMessage(workbook.errorMessage ?: "Không đọc được dữ liệu từ file đã chọn.")
                } else {
                    onSetParsedWorkbook(workbook)
                }
            } catch (e: Exception) {
                onMessage("Lỗi đọc file: ${e.localizedMessage ?: "Không xác định"}")
            } finally {
                isWorkingLocally = false
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Column {
                Text(
                    text = "Nhập & Xuất Excel",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Hỗ trợ file Excel (.xlsx) và CSV chuẩn tiếng Việt UTF-8",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Interactive Column Mapping & Live Preview when a file is loaded
        if (parsedWorkbook != null && mappingConfig != null && importPreview != null) {
            item {
                ExcelMappingCard(
                    workbook = parsedWorkbook,
                    config = mappingConfig,
                    preview = importPreview,
                    isBusy = isBusy,
                    onConfigChange = onUpdateMappingConfig,
                    onCancel = onClearImport,
                    onConfirmAppend = { onConfirmImport(false) },
                    onConfirmReplace = { onConfirmImport(true) },
                )
            }
        }

        // Export Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.TableChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Xuất file Excel (.xlsx)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Gồm 2 trang: Danh sách chi tiết (STT tự động) & Thống kê",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !exportFilteredOnly,
                            onClick = { exportFilteredOnly = false },
                            label = { Text("Toàn bộ (${allRecords.size} em)") },
                        )
                        FilterChip(
                            selected = exportFilteredOnly,
                            onClick = { exportFilteredOnly = true },
                            label = { Text("Đang lọc (${filteredRecords.size} em)") },
                        )
                    }

                    Button(
                        onClick = {
                            exportLauncher.launch("DanhSach_BanSam_$dateStamp.xlsx")
                        },
                        enabled = !isWorkingLocally && !isBusy && targetExportList.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("export_excel_button"),
                    ) {
                        if (isWorkingLocally) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.export_excel))
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isWorkingLocally = true
                                try {
                                    val shareFile = withContext(Dispatchers.IO) {
                                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                        val f = File(dir, "DanhSach_BanSam_$dateStamp.xlsx")
                                        f.writeBytes(XlsxWriter.exportRoster(targetExportList))
                                        f
                                    }
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        shareFile,
                                    )
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "Danh sách Thiếu niên Nhi đồng Bản Sấm")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Chia sẻ file Excel"))
                                } catch (e: Exception) {
                                    onMessage("Không thể chia sẻ file: ${e.localizedMessage}")
                                } finally {
                                    isWorkingLocally = false
                                }
                            }
                        },
                        enabled = !isWorkingLocally && !isBusy && targetExportList.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("share_excel_button"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.share_excel))
                    }
                }
            }
        }

        // Import Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Nhập từ file Excel / CSV",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Hỗ trợ mọi mẫu bảng/cột: tự chọn trang tính, dòng tiêu đề & ghép cột thủ công",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Button(
                        onClick = {
                            importLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = !isWorkingLocally && !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("import_excel_button"),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.import_excel))
                    }

                    OutlinedButton(
                        onClick = { templateLauncher.launch("BanSam_Mau_Chuan.xlsx") },
                        enabled = !isWorkingLocally && !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("download_template_button"),
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.download_template))
                    }

                    OutlinedButton(
                        onClick = onLoadSampleData,
                        enabled = !isWorkingLocally && !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("load_sample_data_button"),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Nạp 8 hồ sơ mẫu Bản Sấm")
                    }
                }
            }
        }

        // Format Guide Info Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Nhập được mọi mẫu file Excel / CSV",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Không cần trùng đúng thứ tự cột mẫu: sau khi chọn file, bạn có thể chọn đúng trang tính (Sheet), dòng tiêu đề, bật gộp 2 dòng tiêu đề nếu file có ô gộp, và tự ghép từng cột vào ứng dụng.\nCác cột phụ không ghép (nếu bật tùy chọn) sẽ tự động giữ lại trong mục Ghi chú để không mất thông tin.\nLưu ý: Nếu dùng file .xls cũ, hãy lưu lại thành .xlsx trước khi nhập.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "file_nhap"
    } catch (_: Exception) {
        uri.lastPathSegment?.substringAfterLast('/') ?: "file_nhap"
    }
}
