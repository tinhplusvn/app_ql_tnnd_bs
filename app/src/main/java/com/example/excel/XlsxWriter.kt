package com.example.excel

import com.example.data.ChildRecord
import com.example.data.EducationLevel
import com.example.data.VillageOption
import com.example.data.sampleBanSamRecords
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object XlsxWriter {

    private val headers = listOf(
        "STT",
        "Họ và tên",
        "Ngày sinh",
        "Tuổi",
        "Giới tính",
        "Khối học",
        "Lớp",
        "Tên bố",
        "Tên mẹ",
        "SĐT phụ huynh",
        "Địa chỉ cũ (Thôn)",
        "Địa chỉ hiện tại",
        "Ghi chú",
    )

    private val columnWidths = listOf(
        7.0, 24.0, 14.0, 8.0, 10.0, 18.0, 13.0, 22.0, 22.0, 16.0, 18.0, 26.0, 24.0
    )

    fun exportRoster(records: List<ChildRecord>, isTemplate: Boolean = false): ByteArray {
        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(Date())
        val title = if (isTemplate) {
            "FILE MẪU DANH SÁCH THIẾU NIÊN NHI ĐỒNG BẢN SẤM"
        } else {
            "DANH SÁCH THIẾU NIÊN NHI ĐỒNG BẢN SẤM"
        }
        val subtitle = if (isTemplate) {
            "Hướng dẫn: Giữ nguyên dòng tiêu đề (dòng 3). Tuổi và khối học sẽ tự động tính khi nhập vào ứng dụng."
        } else {
            "Tổng số: ${records.size} em   |   Ngày xuất: $dateStr"
        }

        val sheet1Xml = buildRosterSheetXml(title, subtitle, records)
        val sheet2Xml = buildSummarySheetXml(records, dateStr)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putXml("[Content_Types].xml", contentTypesXml())
            zip.putXml("_rels/.rels", rootRelsXml())
            zip.putXml("xl/workbook.xml", workbookXml())
            zip.putXml("xl/_rels/workbook.xml.rels", workbookRelsXml())
            zip.putXml("xl/styles.xml", stylesXml())
            zip.putXml("xl/worksheets/sheet1.xml", sheet1Xml)
            zip.putXml("xl/worksheets/sheet2.xml", sheet2Xml)
        }
        return baos.toByteArray()
    }

    fun exportTemplate(): ByteArray = exportRoster(sampleBanSamRecords().take(4), isTemplate = true)

    private fun ZipOutputStream.putXml(entryName: String, xml: String) {
        putNextEntry(ZipEntry(entryName))
        write(xml.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun buildRosterSheetXml(
        title: String,
        subtitle: String,
        records: List<ChildRecord>,
    ): String {
        val sb = StringBuilder(4096)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="3" topLeftCell="A4" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("<cols>")
        columnWidths.forEachIndexed { idx, width ->
            val col = idx + 1
            sb.append("""<col min="$col" max="$col" width="$width" customWidth="1"/>""")
        }
        sb.append("</cols>")
        sb.append("<sheetData>")

        // Row 1: Title
        sb.append("""<row r="1" ht="30" customHeight="1">""")
        sb.append(inlineStrCell("A1", title, styleId = 1))
        for (c in 1 until headers.size) {
            sb.append("""<c r="${colLetter(c)}1" s="1"/>""")
        }
        sb.append("</row>")

        // Row 2: Subtitle
        sb.append("""<row r="2" ht="22" customHeight="1">""")
        sb.append(inlineStrCell("A2", subtitle, styleId = 2))
        for (c in 1 until headers.size) {
            sb.append("""<c r="${colLetter(c)}2" s="2"/>""")
        }
        sb.append("</row>")

        // Row 3: Header row
        sb.append("""<row r="3" ht="28" customHeight="1">""")
        headers.forEachIndexed { idx, h ->
            sb.append(inlineStrCell("${colLetter(idx)}3", h, styleId = 3))
        }
        sb.append("</row>")

        // Data rows
        records.forEachIndexed { index, record ->
            val rowNum = index + 4
            val isAlt = index % 2 == 1
            val textStyle = if (isAlt) 5 else 4
            val centerStyle = if (isAlt) 7 else 6

            sb.append("""<row r="$rowNum" ht="22" customHeight="1">""")
            sb.append(numberCell("A$rowNum", (index + 1).toString(), styleId = centerStyle))
            sb.append(inlineStrCell("B$rowNum", record.fullName, styleId = textStyle))
            sb.append(inlineStrCell("C$rowNum", record.birthDateDisplay, styleId = centerStyle))
            val age = record.age
            if (age != null) {
                sb.append(numberCell("D$rowNum", age.toString(), styleId = centerStyle))
            } else {
                sb.append(inlineStrCell("D$rowNum", "", styleId = centerStyle))
            }
            sb.append(inlineStrCell("E$rowNum", record.gender, styleId = centerStyle))
            sb.append(inlineStrCell("F$rowNum", record.levelEnum.displayName, styleId = textStyle))
            sb.append(inlineStrCell("G$rowNum", record.className, styleId = centerStyle))
            sb.append(inlineStrCell("H$rowNum", record.fatherName, styleId = textStyle))
            sb.append(inlineStrCell("I$rowNum", record.motherName, styleId = textStyle))
            sb.append(inlineStrCell("J$rowNum", record.parentPhone, styleId = centerStyle))
            sb.append(inlineStrCell("K$rowNum", record.oldVillage, styleId = textStyle))
            sb.append(inlineStrCell("L$rowNum", record.currentAddress, styleId = textStyle))
            sb.append(inlineStrCell("M$rowNum", record.notes, styleId = textStyle))
            sb.append("</row>")
        }

        sb.append("</sheetData>")
        val lastCol = colLetter(headers.lastIndex)
        val lastRow = (records.size + 3).coerceAtLeast(3)
        sb.append("""<autoFilter ref="A3:${lastCol}${lastRow}"/>""")
        sb.append("""<mergeCells count="2"><mergeCell ref="A1:${lastCol}1"/><mergeCell ref="A2:${lastCol}2"/></mergeCells>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun buildSummarySheetXml(records: List<ChildRecord>, dateStr: String): String {
        val sb = StringBuilder(2048)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        sb.append("""<col min="1" max="1" width="28" customWidth="1"/>""")
        sb.append("""<col min="2" max="2" width="16" customWidth="1"/>""")
        sb.append("""<col min="3" max="3" width="14" customWidth="1"/>""")
        sb.append("</cols>")
        sb.append("<sheetData>")

        var r = 1
        sb.append("""<row r="$r" ht="28" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "THỐNG KÊ THIẾU NIÊN NHI ĐỒNG BẢN SẤM", 1))
        sb.append("""<c r="B$r" s="1"/><c r="C$r" s="1"/></row>""")

        r++
        sb.append("""<row r="$r" ht="20" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Ngày xuất báo cáo: $dateStr | Tổng: ${records.size} em", 2))
        sb.append("""<c r="B$r" s="2"/><c r="C$r" s="2"/></row>""")

        r += 2
        sb.append("""<row r="$r" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Phân theo khối học", 3))
        sb.append(inlineStrCell("B$r", "Độ tuổi", 3))
        sb.append(inlineStrCell("C$r", "Số lượng", 3))
        sb.append("</row>")

        EducationLevel.entries.forEachIndexed { idx, level ->
            r++
            val s = if (idx % 2 == 1) 5 else 4
            val sc = if (idx % 2 == 1) 7 else 6
            val count = records.count { it.levelEnum == level }
            sb.append("""<row r="$r" ht="21" customHeight="1">""")
            sb.append(inlineStrCell("A$r", level.displayName, s))
            sb.append(inlineStrCell("B$r", level.ageRangeLabel, sc))
            sb.append(numberCell("C$r", count.toString(), sc))
            sb.append("</row>")
        }

        r += 2
        sb.append("""<row r="$r" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Phân theo địa chỉ cũ (Thôn)", 3))
        sb.append(inlineStrCell("B$r", "Tỷ lệ", 3))
        sb.append(inlineStrCell("C$r", "Số lượng", 3))
        sb.append("</row>")

        val villageGroups = VillageOption.defaultVillages.map { v ->
            v to records.count { it.oldVillage.equals(v, ignoreCase = true) }
        }.toMutableList()
        val otherCount = records.count { rec ->
            VillageOption.defaultVillages.none { it.equals(rec.oldVillage, ignoreCase = true) }
        }
        if (otherCount > 0) villageGroups.add("Thôn khác" to otherCount)

        val total = records.size.coerceAtLeast(1)
        villageGroups.forEachIndexed { idx, (label, count) ->
            r++
            val s = if (idx % 2 == 1) 5 else 4
            val sc = if (idx % 2 == 1) 7 else 6
            val pct = if (records.isEmpty()) "0%" else "${(count * 100) / total}%"
            sb.append("""<row r="$r" ht="21" customHeight="1">""")
            sb.append(inlineStrCell("A$r", label, s))
            sb.append(inlineStrCell("B$r", pct, sc))
            sb.append(numberCell("C$r", count.toString(), sc))
            sb.append("</row>")
        }

        r += 2
        sb.append("""<row r="$r" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Phân theo giới tính", 3))
        sb.append(inlineStrCell("B$r", "Tỷ lệ", 3))
        sb.append(inlineStrCell("C$r", "Số lượng", 3))
        sb.append("</row>")

        listOf("Nam", "Nữ", "Khác").forEachIndexed { idx, gender ->
            val count = records.count { it.gender == gender }
            if (gender == "Khác" && count == 0) return@forEachIndexed
            r++
            val s = if (idx % 2 == 1) 5 else 4
            val sc = if (idx % 2 == 1) 7 else 6
            val pct = if (records.isEmpty()) "0%" else "${(count * 100) / total}%"
            sb.append("""<row r="$r" ht="21" customHeight="1">""")
            sb.append(inlineStrCell("A$r", gender, s))
            sb.append(inlineStrCell("B$r", pct, sc))
            sb.append(numberCell("C$r", count.toString(), sc))
            sb.append("</row>")
        }

        sb.append("</sheetData>")
        sb.append("""<mergeCells count="2"><mergeCell ref="A1:C1"/><mergeCell ref="A2:C2"/></mergeCells>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun inlineStrCell(ref: String, value: String, styleId: Int): String =
        """<c r="$ref" s="$styleId" t="inlineStr"><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>"""

    private fun numberCell(ref: String, value: String, styleId: Int): String =
        """<c r="$ref" s="$styleId"><v>$value</v></c>"""

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Danh sách" sheetId="1" r:id="rId1"/>
    <sheet name="Thống kê" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""

    private fun workbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    // Style IDs:
    // 0: default
    // 1: title (emerald bg, white bold 14pt, center)
    // 2: subtitle (soft mint bg, dark emerald italic 10pt, center)
    // 3: table header (emerald bg, white bold 10pt, center, wrapped, border)
    // 4: text cell (white, border)
    // 5: text cell alt (soft cream, border)
    // 6: center cell (white, center, border)
    // 7: center cell alt (soft cream, center, border)
    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="4">
    <font><sz val="10"/><color rgb="FF17201C"/><name val="Arial"/></font>
    <font><b/><sz val="14"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
    <font><i/><sz val="10"/><color rgb="FF0D4732"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
  </fonts>
  <fills count="5">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1B6B4F"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD9F2E7"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF4F3EC"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFC4CEC8"/></left>
      <right style="thin"><color rgb="FFC4CEC8"/></right>
      <top style="thin"><color rgb="FFC4CEC8"/></top>
      <bottom style="thin"><color rgb="FFC4CEC8"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="8">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""
}
