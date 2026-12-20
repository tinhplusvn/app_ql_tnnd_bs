package com.example

import com.example.data.EducationLevel
import com.example.data.VillageOption
import com.example.data.calculateAge
import com.example.data.normalizeDateInput
import com.example.data.normalizePhoneInput
import com.example.data.sampleBanSamRecords
import com.example.excel.ExcelImporter
import com.example.excel.ImportField
import com.example.excel.ImportMappingConfig
import com.example.excel.XlsxWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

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

    @Test
    fun customCsvLayout_preservesExtraColumnsAndSupportsManualMapping() {
        val csv = """
            BÁO CÁO THIẾU NHI NĂM 2026
            Mã HS;Xóm;Tên bé;Dân tộc;Sở thích;Số tuổi
            HS01;Bãi Cả;Lò Văn Minh;Thái;Đá bóng;8
            HS02;Sấm 2;Hoàng Thị Lan;Mường;Vẽ tranh;13
        """.trimIndent()

        val workbook = ExcelImporter.parseWorkbook(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            "danh_sach_custom.csv",
        )
        assertNull(workbook.errorMessage)
        assertEquals(1, workbook.sheets.size)

        val suggested = ExcelImporter.suggestMappingConfig(workbook, 0)
        assertEquals(1, suggested.headerRowIndex)
        assertEquals(2, suggested.fieldMapping[ImportField.FULL_NAME])
        assertEquals(1, suggested.fieldMapping[ImportField.OLD_VILLAGE])
        assertEquals(5, suggested.fieldMapping[ImportField.AGE])

        val preview = ExcelImporter.buildPreview(workbook, suggested)
        assertNull(preview.errorMessage)
        assertEquals(2, preview.records.size)
        assertEquals("Lò Văn Minh", preview.records[0].fullName)
        assertEquals("Thôn Bãi Cả", preview.records[0].oldVillage)
        assertEquals(EducationLevel.TIEU_HOC, preview.records[0].levelEnum)
        assertEquals(EducationLevel.THCS, preview.records[1].levelEnum)
        assertTrue(preview.extraColumnNames.contains("Dân tộc"))
        assertTrue(preview.extraColumnNames.contains("Sở thích"))
        assertTrue(preview.records[0].notes.contains("Dân tộc: Thái"))
        assertTrue(preview.records[0].notes.contains("Sở thích: Đá bóng"))

        // Manual override disabling extra columns and remapping columns explicitly
        val manual = ImportMappingConfig(
            sheetIndex = 0,
            headerRowIndex = 1,
            fieldMapping = mapOf(
                ImportField.FULL_NAME to 2,
                ImportField.NOTES to 4,
            ),
            keepExtraColumnsInNotes = false,
        )
        val manualPreview = ExcelImporter.buildPreview(workbook, manual)
        assertEquals("Đá bóng", manualPreview.records[0].notes)
        assertFalse(manualPreview.records[0].notes.contains("Dân tộc"))
    }

    @Test
    fun mergedTwoRowHeader_detectsFatherAndMotherAndAgeFallback() {
        val csv = """
            STT,Họ và tên,Phụ huynh,,Tuổi,Thôn
            ,,Bố,Mẹ,,
            1,Nguyễn Bảo An,Nguyễn Văn Hùng,Trần Thị Mai,4,sam 3
        """.trimIndent()

        val workbook = ExcelImporter.parseWorkbook(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            "merged.csv",
        )
        val config = ExcelImporter.suggestMappingConfig(workbook, 0)
        assertTrue(config.mergeTwoHeaderRows)
        assertEquals(1, config.headerRowIndex)
        assertEquals(2, config.fieldMapping[ImportField.FATHER_NAME])
        assertEquals(3, config.fieldMapping[ImportField.MOTHER_NAME])

        val preview = ExcelImporter.buildPreview(workbook, config)
        assertNull(preview.errorMessage)
        assertEquals(1, preview.records.size)
        val rec = preview.records[0]
        assertEquals("Nguyễn Bảo An", rec.fullName)
        assertEquals("Nguyễn Văn Hùng", rec.fatherName)
        assertEquals("Trần Thị Mai", rec.motherName)
        assertEquals("Thôn Sấm 3", rec.oldVillage)
        assertEquals(EducationLevel.MAM_NON, rec.levelEnum)
    }

    @Test
    fun multiSheetXlsx_allowsSelectingSecondSheet() {
        val bytes = buildTwoSheetTestXlsx()
        val workbook = ExcelImporter.parseWorkbook(ByteArrayInputStream(bytes), "multi.xlsx")
        assertNull(workbook.errorMessage)
        assertEquals(2, workbook.sheets.size)
        assertEquals("Thống kê", workbook.sheets[0].name)
        assertEquals("DS Thiếu nhi", workbook.sheets[1].name)

        val config = ExcelImporter.suggestMappingConfig(workbook, 1)
        val preview = ExcelImporter.buildPreview(workbook, config)
        assertNull(preview.errorMessage)
        assertEquals(1, preview.records.size)
        assertEquals("Phạm Gia Huy", preview.records[0].fullName)
        assertEquals("Thôn Sấm 1", preview.records[0].oldVillage)
        assertEquals("0987654321", preview.records[0].parentPhone)
        assertEquals(EducationLevel.THPT, preview.records[0].levelEnum)
    }

    private fun buildTwoSheetTestXlsx(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun put(path: String, xml: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put(
                "xl/workbook.xml",
                """<workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Thống kê" sheetId="1" r:id="rId1"/><sheet name="DS Thiếu nhi" sheetId="2" r:id="rId2"/></sheets></workbook>"""
            )
            put(
                "xl/_rels/workbook.xml.rels",
                """<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Target="worksheets/sheet2.xml"/></Relationships>"""
            )
            put(
                "xl/worksheets/sheet1.xml",
                """<worksheet><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Tổng số</t></is></c><c r="B1"><v>1</v></c></row></sheetData></worksheet>"""
            )
            put(
                "xl/worksheets/sheet2.xml",
                """<worksheet><sheetData>
                    <row r="1"><c r="A1" t="inlineStr"><is><t>Tên trẻ</t></is></c><c r="B1" t="inlineStr"><is><t>Năm sinh</t></is></c><c r="C1" t="inlineStr"><is><t>Bản</t></is></c><c r="D1" t="inlineStr"><is><t>Zalo</t></is></c></row>
                    <row r="2"><c r="A2" t="inlineStr"><is><t>Phạm Gia Huy</t></is></c><c r="B2"><v>2009.0</v></c><c r="C2" t="inlineStr"><is><t>Sấm 1</t></is></c><c r="D2" t="inlineStr"><is><t>987654321</t></is></c></row>
                </sheetData></worksheet>"""
            )
        }
        return baos.toByteArray()
    }
}
