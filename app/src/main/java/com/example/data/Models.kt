package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

enum class EducationLevel(
    val displayName: String,
    val shortName: String,
    val ageRangeLabel: String,
) {
    MAM_NON("Mầm non / Mẫu giáo", "Mầm non", "3–5 tuổi"),
    TIEU_HOC("Tiểu học", "Tiểu học", "6–10 tuổi"),
    THCS("THCS", "THCS", "11–15 tuổi"),
    THPT("THPT", "THPT", "Trên 15 tuổi");

    companion object {
        fun fromRaw(raw: String?): EducationLevel? {
            if (raw.isNullOrBlank()) return null
            val byName = entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            if (byName != null) return byName
            val norm = normalizeText(raw)
            return when {
                norm.contains("mam non") || norm.contains("mau giao") || norm.contains("nha tre") || norm == "mn" || norm == "mg" -> MAM_NON
                norm.contains("tieu hoc") || norm.contains("cap 1") || norm == "th" -> TIEU_HOC
                norm.contains("thcs") || norm.contains("trung hoc co so") || norm.contains("cap 2") -> THCS
                norm.contains("thpt") || norm.contains("trung hoc pho thong") || norm.contains("cap 3") -> THPT
                else -> null
            }
        }

        fun fromAge(age: Int?): EducationLevel {
            if (age == null) return TIEU_HOC
            return when {
                age <= 5 -> MAM_NON
                age in 6..10 -> TIEU_HOC
                age in 11..15 -> THCS
                else -> THPT
            }
        }
    }
}

enum class VillageOption(val label: String) {
    SAM_1("Thôn Sấm 1"),
    SAM_2("Thôn Sấm 2"),
    SAM_3("Thôn Sấm 3"),
    BAI_CA("Thôn Bãi Cả"),
    OTHER("Khác");

    companion object {
        val defaultVillages = listOf(SAM_1.label, SAM_2.label, SAM_3.label, BAI_CA.label)

        fun normalize(raw: String?): String {
            if (raw.isNullOrBlank()) return SAM_1.label
            val trimmed = raw.trim()
            val norm = normalizeText(trimmed)
            return when {
                norm.contains("sam 1") || norm.contains("sam1") || norm == "thon 1" || norm == "1" -> SAM_1.label
                norm.contains("sam 2") || norm.contains("sam2") || norm == "thon 2" || norm == "2" -> SAM_2.label
                norm.contains("sam 3") || norm.contains("sam3") || norm == "thon 3" || norm == "3" -> SAM_3.label
                norm.contains("bai ca") || norm.contains("baica") -> BAI_CA.label
                else -> trimmed.take(80)
            }
        }
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("Theo hệ thống"),
    LIGHT("Giao diện sáng"),
    DARK("Giao diện tối");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

@Keep
@IgnoreExtraProperties
data class ChildRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val dateOfBirth: String = "",
    val gender: String = "Nam",
    val className: String = "",
    val educationLevel: String = EducationLevel.TIEU_HOC.name,
    val fatherName: String = "",
    val motherName: String = "",
    val parentPhone: String = "",
    val oldVillage: String = VillageOption.SAM_1.label,
    val currentAddress: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val levelEnum: EducationLevel
        get() = EducationLevel.fromRaw(educationLevel) ?: EducationLevel.fromAge(age)

    val age: Int?
        get() = calculateAge(dateOfBirth)

    val ageDisplay: String
        get() {
            val a = age ?: return "—"
            return if (a < 1) "< 1 tuổi" else "$a tuổi"
        }

    val birthDateDisplay: String
        get() = formatBirthDateForDisplay(dateOfBirth)

    val birthYearDisplay: String
        get() = parseBirthYear(dateOfBirth)?.toString() ?: ""

    val searchableText: String
        get() = normalizeText(
            "$fullName $fatherName $motherName $parentPhone $className ${levelEnum.displayName} $oldVillage $currentAddress $notes"
        )
}

fun normalizeText(input: String): String {
    val replaced = input
        .replace('đ', 'd')
        .replace('Đ', 'D')
    val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
    return decomposed
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("\\s+"), " ")
        .trim()
}

fun parseBirthYear(raw: String): Int? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val iso = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(trimmed)
    if (iso != null) return iso.groupValues[1].toIntOrNull()
    val yearOnly = Regex("^(\\d{4})$").find(trimmed)
    if (yearOnly != null) return yearOnly.groupValues[1].toIntOrNull()
    return null
}

fun calculateAge(dateOfBirth: String, today: Calendar = Calendar.getInstance()): Int? {
    val trimmed = dateOfBirth.trim()
    if (trimmed.isEmpty()) return null

    val isoMatch = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(trimmed)
    if (isoMatch != null) {
        val year = isoMatch.groupValues[1].toIntOrNull() ?: return null
        val month = isoMatch.groupValues[2].toIntOrNull() ?: return null
        val day = isoMatch.groupValues[3].toIntOrNull() ?: return null
        var age = today.get(Calendar.YEAR) - year
        val currentMonth = today.get(Calendar.MONTH) + 1
        val currentDay = today.get(Calendar.DAY_OF_MONTH)
        if (currentMonth < month || (currentMonth == month && currentDay < day)) {
            age -= 1
        }
        return age.coerceAtLeast(0)
    }

    val yearOnlyMatch = Regex("^(\\d{4})$").find(trimmed)
    if (yearOnlyMatch != null) {
        val year = yearOnlyMatch.groupValues[1].toIntOrNull() ?: return null
        return (today.get(Calendar.YEAR) - year).coerceAtLeast(0)
    }

    return null
}

fun formatBirthDateForDisplay(raw: String): String {
    val trimmed = raw.trim()
    val isoMatch = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(trimmed)
    return if (isoMatch != null) {
        "${isoMatch.groupValues[3]}/${isoMatch.groupValues[2]}/${isoMatch.groupValues[1]}"
    } else {
        trimmed
    }
}

fun normalizeDateInput(raw: String): String {
    val cleaned = raw.trim()
    if (cleaned.isEmpty()) return ""

    // Already yyyy-MM-dd
    val isoMatch = Regex("^(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})$").find(cleaned)
    if (isoMatch != null) {
        val y = isoMatch.groupValues[1].toIntOrNull() ?: return ""
        val m = isoMatch.groupValues[2].toIntOrNull() ?: return ""
        val d = isoMatch.groupValues[3].toIntOrNull() ?: return ""
        if (y in 1990..2035 && m in 1..12 && d in 1..31) {
            return String.format(Locale.ROOT, "%04d-%02d-%02d", y, m, d)
        }
    }

    // dd/MM/yyyy or dd-MM-yyyy
    val vnMatch = Regex("^(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4})$").find(cleaned)
    if (vnMatch != null) {
        val d = vnMatch.groupValues[1].toIntOrNull() ?: return ""
        val m = vnMatch.groupValues[2].toIntOrNull() ?: return ""
        val y = vnMatch.groupValues[3].toIntOrNull() ?: return ""
        if (y in 1990..2035 && m in 1..12 && d in 1..31) {
            return String.format(Locale.ROOT, "%04d-%02d-%02d", y, m, d)
        }
    }

    // Year only
    val yearMatch = Regex("^(\\d{4})(?:\\.0+)?$").find(cleaned)
    if (yearMatch != null) {
        val y = yearMatch.groupValues[1].toIntOrNull() ?: return ""
        if (y in 1990..2035) return y.toString()
    }

    // Excel date serial number (days since 1899-12-30)
    val serial = cleaned.toDoubleOrNull()
    if (serial != null && serial in 32874.0..51501.0) { // ~1990..2040
        val cal = Calendar.getInstance(Locale.ROOT).apply {
            clear()
            set(1899, Calendar.DECEMBER, 30)
            add(Calendar.DAY_OF_YEAR, serial.toInt())
        }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.ROOT, "%04d-%02d-%02d", y, m, d)
    }

    return ""
}

fun normalizePhoneInput(raw: String): String {
    val cleaned = raw.trim().replace(Regex("\\.0+$"), "")
    if (cleaned.isEmpty()) return ""
    val digitsOnly = cleaned.filter { it.isDigit() || it == '+' }
    // If Excel stripped the leading 0 on a 9-digit Vietnamese mobile number
    if (digitsOnly.length == 9 && digitsOnly.firstOrNull() in listOf('3', '5', '7', '8', '9')) {
        return "0$digitsOnly"
    }
    return digitsOnly.take(25)
}

fun normalizeGender(raw: String?): String {
    val norm = normalizeText(raw.orEmpty())
    return when {
        norm.startsWith("nu") || norm == "f" || norm == "female" || norm == "gai" -> "Nữ"
        norm.startsWith("nam") || norm == "m" || norm == "male" || norm == "trai" -> "Nam"
        norm == "khac" -> "Khác"
        else -> "Nam"
    }
}

fun sampleBanSamRecords(): List<ChildRecord> = listOf(
    ChildRecord(
        fullName = "Lò Minh Khang",
        dateOfBirth = "2022-04-15",
        gender = "Nam",
        className = "Mẫu giáo 4A",
        educationLevel = EducationLevel.MAM_NON.name,
        fatherName = "Lò Văn Tuấn",
        motherName = "Cầm Thị Lan",
        parentPhone = "0981234501",
        oldVillage = VillageOption.SAM_1.label,
        currentAddress = "Gần Nhà văn hóa Bản Sấm",
        notes = "Bé ngoan, thích vẽ tranh",
    ),
    ChildRecord(
        fullName = "Nguyễn Ngọc Diệp",
        dateOfBirth = "2021-09-20",
        gender = "Nữ",
        className = "Mẫu giáo 5B",
        educationLevel = EducationLevel.MAM_NON.name,
        fatherName = "Nguyễn Đức Mạnh",
        motherName = "Hoàng Thị Mai",
        parentPhone = "0972345602",
        oldVillage = VillageOption.BAI_CA.label,
        currentAddress = "Đầu cầu Bãi Cả",
        notes = "",
    ),
    ChildRecord(
        fullName = "Quàng Gia Bảo",
        dateOfBirth = "2018-03-08",
        gender = "Nam",
        className = "3A",
        educationLevel = EducationLevel.TIEU_HOC.name,
        fatherName = "Quàng Văn Bình",
        motherName = "Lò Thị Hương",
        parentPhone = "0913456703",
        oldVillage = VillageOption.SAM_2.label,
        currentAddress = "Cạnh suối Bản Sấm 2",
        notes = "Đội văn nghệ thiếu nhi",
    ),
    ChildRecord(
        fullName = "Trần Bảo Trâm",
        dateOfBirth = "2016-11-12",
        gender = "Nữ",
        className = "5B",
        educationLevel = EducationLevel.TIEU_HOC.name,
        fatherName = "Trần Văn Nam",
        motherName = "Lê Thị Thu",
        parentPhone = "0964567804",
        oldVillage = VillageOption.SAM_3.label,
        currentAddress = "Xóm đồi Thôn Sấm 3",
        notes = "Học sinh giỏi cấp trường",
    ),
    ChildRecord(
        fullName = "Vũ Hoàng Quân",
        dateOfBirth = "2014-07-02",
        gender = "Nam",
        className = "7A",
        educationLevel = EducationLevel.THCS.name,
        fatherName = "Vũ Văn Long",
        motherName = "Phạm Thị Nga",
        parentPhone = "0905678905",
        oldVillage = VillageOption.SAM_1.label,
        currentAddress = "Tổ 2, Bản Sấm",
        notes = "Tham gia đội bóng đá",
    ),
    ChildRecord(
        fullName = "Cầm Thị Phương Linh",
        dateOfBirth = "2012-01-25",
        gender = "Nữ",
        className = "9C",
        educationLevel = EducationLevel.THCS.name,
        fatherName = "Cầm Văn Hải",
        motherName = "Lò Thị Yến",
        parentPhone = "0946789006",
        oldVillage = VillageOption.SAM_2.label,
        currentAddress = "Khu trung tâm Sấm 2",
        notes = "Lớp trưởng, năng nổ hoạt động Đoàn - Đội",
    ),
    ChildRecord(
        fullName = "Phạm Đức Anh",
        dateOfBirth = "2010-05-19",
        gender = "Nam",
        className = "11A1",
        educationLevel = EducationLevel.THPT.name,
        fatherName = "Phạm Minh Đức",
        motherName = "Nguyễn Thị Hồng",
        parentPhone = "0937890107",
        oldVillage = VillageOption.BAI_CA.label,
        currentAddress = "Ngã ba Thôn Bãi Cả",
        notes = "Phụ trách sinh hoạt hè cho các em nhỏ",
    ),
    ChildRecord(
        fullName = "Lê Thị Khánh Vy",
        dateOfBirth = "2009-10-30",
        gender = "Nữ",
        className = "12A2",
        educationLevel = EducationLevel.THPT.name,
        fatherName = "Lê Văn Sơn",
        motherName = "Đỗ Thị Hạnh",
        parentPhone = "0928901208",
        oldVillage = VillageOption.SAM_3.label,
        currentAddress = "Đường liên thôn Sấm 3",
        notes = "Đoàn viên ưu tú",
    ),
)
