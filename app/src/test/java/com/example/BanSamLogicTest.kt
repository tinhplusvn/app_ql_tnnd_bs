package com.example

import com.example.data.EducationLevel
import com.example.data.VillageOption
import com.example.data.calculateAge
import com.example.data.normalizeDateInput
import com.example.data.normalizePhoneInput
import com.example.data.sampleBanSamRecords
import com.example.excel.ExcelImporter
import com.example.excel.XlsxWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.Calendar

class BanSamLogicTest {

    @Test
    fun educationLevel_autoAssignsFromAge() {
        assertEquals(EducationLevel.MAM_NON, EducationLevel.fromAge(2))
        assertEquals(EducationLevel.MAM_NON, EducationLevel.fromAge(3))
        assertEquals(EducationLevel.MAM_NON, EducationLevel.fromAge(5))
        assertEquals(EducationLevel.TIEU_HOC, EducationLevel.fromAge(6))
        assertEquals(EducationLevel.TIEU_HOC, EducationLevel.fromAge(10))
        assertEquals(EducationLevel.THCS, EducationLevel.fromAge(11))
        assertEquals(EducationLevel.THCS, EducationLevel.fromAge(15))
        assertEquals(EducationLevel.THPT, EducationLevel.fromAge(16))
        assertEquals(EducationLevel.THPT, EducationLevel.fromAge(18))
    }

    @Test
    fun calculateAge_handlesExactDateAndYearOnly() {
        val today = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 19)
        }
        assertEquals(10, calculateAge("2016-05-10", today))
        assertEquals(9, calculateAge("2016-12-25", today))
        assertEquals(15, calculateAge("2011", today))
        assertNull(calculateAge("", today))
    }

    @Test
    fun villageAndPhoneNormalization_matchExpectedFormats() {
        assertEquals("Thôn Sấm 1", VillageOption.normalize("sam 1"))
        assertEquals("Thôn Sấm 2", VillageOption.normalize("Thôn Sấm 2"))
        assertEquals("Thôn Sấm 3", VillageOption.normalize("3"))
        assertEquals("Thôn Bãi Cả", VillageOption.normalize("bai ca"))
        assertEquals("0912345678", normalizePhoneInput("912345678"))
        assertEquals("2016-08-15", normalizeDateInput("15/08/2016"))
    }

    @Test
    fun xlsxRoundTrip_preservesVietnameseFieldsAndCounts() {
        val sample = sampleBanSamRecords()
        val xlsxBytes = XlsxWriter.exportRoster(sample)
        assertTrue(xlsxBytes.isNotEmpty())

        val preview = ExcelImporter.parseStream(ByteArrayInputStream(xlsxBytes), "test.xlsx")
        assertNull(preview.errorMessage)
        assertEquals(sample.size, preview.records.size)
        assertEquals(sample[0].fullName, preview.records[0].fullName)
        assertEquals(sample[0].fatherName, preview.records[0].fatherName)
        assertEquals(sample[0].motherName, preview.records[0].motherName)
        assertEquals(sample[0].parentPhone, preview.records[0].parentPhone)
        assertEquals(sample[0].oldVillage, preview.records[0].oldVillage)
        assertEquals(sample[0].levelEnum, preview.records[0].levelEnum)
    }
}
