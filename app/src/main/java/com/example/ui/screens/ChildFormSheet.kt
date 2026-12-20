package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ChildRecord
import com.example.data.EducationLevel
import com.example.data.VillageOption
import com.example.data.calculateAge
import com.example.data.formatBirthDateForDisplay
import com.example.data.normalizeDateInput
import com.example.data.normalizePhoneInput
import com.example.ui.components.accentColor
import com.example.ui.components.containerColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChildFormSheet(
    initialRecord: ChildRecord?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (existingId: String?, record: ChildRecord) -> Unit,
) {
    val isEditing = initialRecord != null && initialRecord.id.isNotBlank()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var fullName by remember(initialRecord) { mutableStateOf(initialRecord?.fullName.orEmpty()) }
    var dobText by remember(initialRecord) {
        mutableStateOf(
            if (initialRecord != null) formatBirthDateForDisplay(initialRecord.dateOfBirth) else ""
        )
    }
    var gender by remember(initialRecord) { mutableStateOf(initialRecord?.gender ?: "Nam") }
    var className by remember(initialRecord) { mutableStateOf(initialRecord?.className.orEmpty()) }
    var autoAssignLevel by remember(initialRecord) { mutableStateOf(true) }
    var selectedLevel by remember(initialRecord) {
        mutableStateOf(initialRecord?.levelEnum ?: EducationLevel.TIEU_HOC)
    }
    var fatherName by remember(initialRecord) { mutableStateOf(initialRecord?.fatherName.orEmpty()) }
    var motherName by remember(initialRecord) { mutableStateOf(initialRecord?.motherName.orEmpty()) }
    var parentPhone by remember(initialRecord) { mutableStateOf(initialRecord?.parentPhone.orEmpty()) }

    val initialVillage = initialRecord?.oldVillage?.ifBlank { VillageOption.SAM_1.label } ?: VillageOption.SAM_1.label
    val isDefaultVillage = VillageOption.defaultVillages.any { it.equals(initialVillage, ignoreCase = true) }
    var selectedVillageOption by remember(initialRecord) {
        mutableStateOf(if (isDefaultVillage) initialVillage else VillageOption.OTHER.label)
    }
    var customVillage by remember(initialRecord) {
        mutableStateOf(if (isDefaultVillage) "" else initialVillage)
    }

    var currentAddress by remember(initialRecord) { mutableStateOf(initialRecord?.currentAddress.orEmpty()) }
    var notes by remember(initialRecord) { mutableStateOf(initialRecord?.notes.orEmpty()) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val normalizedDob = remember(dobText) { normalizeDateInput(dobText) }
    val calculatedAge = remember(normalizedDob) { calculateAge(normalizedDob) }
    val effectiveLevel = remember(autoAssignLevel, calculatedAge, selectedLevel) {
        if (autoAssignLevel && calculatedAge != null) {
            EducationLevel.fromAge(calculatedAge)
        } else {
            selectedLevel
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = datePickerState.selectedDateMillis
                        if (millis != null) {
                            val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            dobText = fmt.format(Date(millis))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Chọn ngày")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Đóng")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (isEditing) "Cập nhật hồ sơ" else "Thêm thiếu niên / nhi đồng",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Đóng")
                }
            }

            // Full Name
            OutlinedTextField(
                value = fullName,
                onValueChange = {
                    if (it.length <= 100) {
                        fullName = it
                        nameError = null
                    }
                },
                label = { Text("Họ và tên *") },
                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                isError = nameError != null,
                supportingText = nameError?.let { msg -> { Text(msg) } },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_fullname_input"),
            )

            // Date of Birth + Calendar Picker
            OutlinedTextField(
                value = dobText,
                onValueChange = { if (it.length <= 10) dobText = it },
                label = { Text("Ngày sinh (dd/MM/yyyy hoặc năm sinh)") },
                placeholder = { Text("Ví dụ: 15/08/2016 hoặc 2016") },
                leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = "Chọn từ lịch",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_dob_input"),
            )

            // Auto Age & Education Level Live Banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = effectiveLevel.containerColor().copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = effectiveLevel.accentColor(),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (calculatedAge != null) {
                                "Tuổi tính tự động: $calculatedAge tuổi → ${effectiveLevel.shortName}"
                            } else {
                                "Nhập ngày hoặc năm sinh để tự động tính tuổi"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = effectiveLevel.accentColor(),
                        )
                        Text(
                            text = "Mầm non: 3–5 | Tiểu học: 6–10 | THCS: 11–15 | THPT: >15",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Gender
            Text(
                text = "Giới tính",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Nam", "Nữ", "Khác").forEach { option ->
                    FilterChip(
                        selected = gender == option,
                        onClick = { gender = option },
                        label = { Text(option) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }

            // Auto assign toggle + manual level selection
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Tự động chia khối theo tuổi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Switch(
                    checked = autoAssignLevel,
                    onCheckedChange = {
                        autoAssignLevel = it
                        if (!it) selectedLevel = effectiveLevel
                    },
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EducationLevel.entries.forEach { level ->
                    val isSelected = effectiveLevel == level
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            autoAssignLevel = false
                            selectedLevel = level
                        },
                        label = { Text("${level.shortName} (${level.ageRangeLabel})") },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = level.containerColor(),
                            selectedLabelColor = level.accentColor(),
                        ),
                    )
                }
            }

            // Class Name
            OutlinedTextField(
                value = className,
                onValueChange = { if (it.length <= 40) className = it },
                label = { Text("Lớp học") },
                placeholder = { Text("Ví dụ: Mẫu giáo 4A, 3B, 7A, 11A2") },
                leadingIcon = { Icon(Icons.Rounded.School, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_class_input"),
            )

            // Separate Father & Mother Name fields
            Text(
                text = "Thông tin phụ huynh",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp),
            )

            OutlinedTextField(
                value = fatherName,
                onValueChange = { if (it.length <= 100) fatherName = it },
                label = { Text("Tên bố") },
                leadingIcon = { Icon(Icons.Rounded.Face, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_father_input"),
            )

            OutlinedTextField(
                value = motherName,
                onValueChange = { if (it.length <= 100) motherName = it },
                label = { Text("Tên mẹ") },
                leadingIcon = { Icon(Icons.Rounded.Face, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_mother_input"),
            )

            OutlinedTextField(
                value = parentPhone,
                onValueChange = { if (it.length <= 25) parentPhone = it },
                label = { Text("SĐT phụ huynh") },
                leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_phone_input"),
            )

            // Address Section
            Text(
                text = "Địa chỉ",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp),
            )

            Text(
                text = "Địa chỉ cũ (Thôn bản)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (VillageOption.defaultVillages + VillageOption.OTHER.label).forEach { v ->
                    FilterChip(
                        selected = selectedVillageOption == v,
                        onClick = { selectedVillageOption = v },
                        label = { Text(v) },
                        leadingIcon = if (selectedVillageOption == v) {
                            { Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    )
                }
            }

            if (selectedVillageOption == VillageOption.OTHER.label) {
                OutlinedTextField(
                    value = customVillage,
                    onValueChange = { if (it.length <= 80) customVillage = it },
                    label = { Text("Nhập tên thôn cũ khác") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = currentAddress,
                onValueChange = { if (it.length <= 200) currentAddress = it },
                label = { Text("Địa chỉ hiện tại / Chi tiết") },
                placeholder = { Text("Số nhà, xóm, gần nhà văn hóa…") },
                leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null) },
                maxLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_address_input"),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 300) notes = it },
                label = { Text("Ghi chú") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = {
                    val trimmedName = fullName.trim()
                    if (trimmedName.isEmpty()) {
                        nameError = "Vui lòng nhập họ và tên."
                        return@Button
                    }
                    val finalVillage = if (selectedVillageOption == VillageOption.OTHER.label) {
                        customVillage.trim().ifBlank { VillageOption.OTHER.label }
                    } else {
                        selectedVillageOption
                    }
                    val finalRecord = ChildRecord(
                        id = initialRecord?.id.orEmpty(),
                        userId = initialRecord?.userId.orEmpty(),
                        fullName = trimmedName,
                        dateOfBirth = normalizedDob.ifEmpty { dobText.trim().take(10) },
                        gender = gender,
                        className = className.trim(),
                        educationLevel = effectiveLevel.name,
                        fatherName = fatherName.trim(),
                        motherName = motherName.trim(),
                        parentPhone = normalizePhoneInput(parentPhone),
                        oldVillage = finalVillage,
                        currentAddress = currentAddress.trim(),
                        notes = notes.trim(),
                    )
                    onSave(initialRecord?.id?.takeIf { it.isNotBlank() }, finalRecord)
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("form_save_button"),
            ) {
                Text(
                    text = if (isEditing) "Lưu thay đổi" else "Thêm vào danh sách",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
