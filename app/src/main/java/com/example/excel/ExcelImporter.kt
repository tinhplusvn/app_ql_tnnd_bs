package com.example.excel

import com.example.data.ChildRecord
import com.example.data.EducationLevel
import com.example.data.VillageOption
import com.example.data.calculateAge
import com.example.data.normalizeDateInput
import com.example.data.normalizeGender
import com.example.data.normalizePhoneInput
import com.example.data.normalizeText
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

data class ImportPreview(
    val records: List<ChildRecord>,
    val skippedRows: Int,
    val headerRowIndex: Int,
    val fileFormat: String,
    val errorMessage: String? = null,
)

object ExcelImporter {

    private enum class FieldKey {
        FULL_NAME,
        DOB,
        BIRTH_YEAR,
        GENDER,
        LEVEL,
        CLASS_NAME,
        FATHER,
        MOTHER,
        PHONE,
        OLD_VILLAGE,
        CURRENT_ADDRESS,
        NOTES,
    }

    fun parseStream(inputStream: InputStream, fileName: String? = null): ImportPreview {
        val bytes = try {
            inputStream.readBytes()
        } catch (e: Exception) {
            return ImportPreview(emptyList(), 0, -1, "Không xác định", "Không đọc được nội dung file: ${e.localizedMessage}")
        }

        if (bytes.isEmpty()) {
            return ImportPreview(emptyList(), 0, -1, "Trống", "File đã chọn đang trống.")
        }

        val isZip = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte())

        val isLegacyXls = bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() &&
            bytes[1] == 0xCF.toByte()

        if (isLegacyXls) {
            return ImportPreview(
                emptyList(),
                0,
                -1,
                ".xls",
                "Định dạng Excel cũ (.xls) chưa được hỗ trợ. Vui lòng mở file bằng Excel và lưu lại dưới dạng .xlsx hoặc .csv."
            )
        }

        return if (isZip || fileName?.endsWith(".xlsx", ignoreCase = true) == true) {
            parseXlsx(bytes)
        } else {
            parseCsv(bytes)
        }
    }

    private fun parseXlsx(bytes: ByteArray): ImportPreview {
        return try {
            val entries = mutableMapOf<String, ByteArray>()
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        entries[entry.name.lowercase()] = zis.readBytes()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val sharedStrings = entries["xl/sharedstrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
            val sheetEntryBytes = resolveFirstWorksheetBytes(entries)
                ?: return ImportPreview(emptyList(), 0, -1, ".xlsx", "Không tìm thấy trang tính dữ liệu trong file Excel.")

            val rows = parseWorksheetRows(sheetEntryBytes, sharedStrings)
            convertRowsToPreview(rows, ".xlsx")
        } catch (e: Exception) {
            ImportPreview(emptyList(), 0, -1, ".xlsx", "Không thể đọc file Excel (.xlsx): ${e.localizedMessage ?: "lỗi định dạng"}")
        }
    }

    private fun resolveFirstWorksheetBytes(entries: Map<String, ByteArray>): ByteArray? {
        val workbookBytes = entries["xl/workbook.xml"]
        val relsBytes = entries["xl/_rels/workbook.xml.rels"]
        if (workbookBytes != null && relsBytes != null) {
            val firstRelId = parseFirstSheetRelId(workbookBytes)
            if (firstRelId != null) {
                val target = parseRelTarget(relsBytes, firstRelId)
                if (target != null) {
                    val normalizedTarget = if (target.startsWith("/")) {
                        target.removePrefix("/")
                    } else if (target.startsWith("xl/")) {
                        target
                    } else {
                        "xl/$target"
                    }.lowercase()
                    entries[normalizedTarget]?.let { return it }
                }
            }
        }
        return entries["xl/worksheets/sheet1.xml"]
            ?: entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }?.value
    }

    private fun parseFirstSheetRelId(xmlBytes: ByteArray): String? {
        val doc = parseXmlDocument(xmlBytes)
        val sheets = doc.getElementsByTagName("*")
        for (i in 0 until sheets.length) {
            val node = sheets.item(i) as? Element ?: continue
            if (localName(node) == "sheet") {
                val attrs = node.attributes
                for (a in 0 until attrs.length) {
                    val attr = attrs.item(a)
                    if (attr.nodeName == "r:id" || attr.nodeName == "id") {
                        return attr.nodeValue
                    }
                }
            }
        }
        return null
    }

    private fun parseRelTarget(xmlBytes: ByteArray, relId: String): String? {
        val doc = parseXmlDocument(xmlBytes)
        val nodes = doc.getElementsByTagName("*")
        for (i in 0 until nodes.length) {
            val elem = nodes.item(i) as? Element ?: continue
            if (localName(elem) == "Relationship" && elem.getAttribute("Id") == relId) {
                return elem.getAttribute("Target").takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val doc = parseXmlDocument(xmlBytes)
        val nodes = doc.getElementsByTagName("*")
        for (i in 0 until nodes.length) {
            val elem = nodes.item(i) as? Element ?: continue
            if (localName(elem) == "si") {
                val sb = StringBuilder()
                collectTextExcludingPhonetic(elem, sb)
                result.add(sb.toString())
            }
        }
        return result
    }

    private fun collectTextExcludingPhonetic(node: Node, out: StringBuilder) {
        val children = node.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child is Element) {
                val name = localName(child)
                when (name) {
                    "rPh" -> continue
                    "t" -> out.append(child.textContent ?: "")
                    else -> collectTextExcludingPhonetic(child, out)
                }
            }
        }
    }

    private fun parseWorksheetRows(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val doc = parseXmlDocument(xmlBytes)
        val allNodes = doc.getElementsByTagName("*")

        for (i in 0 until allNodes.length) {
            val rowElem = allNodes.item(i) as? Element ?: continue
            if (localName(rowElem) != "row") continue

            val rowCells = mutableMapOf<Int, String>()
            var nextCol = 0
            val cellNodes = rowElem.childNodes
            for (c in 0 until cellNodes.length) {
                val cellElem = cellNodes.item(c) as? Element ?: continue
                if (localName(cellElem) != "c") continue

                val ref = cellElem.getAttribute("r")
                val colIdx = if (ref.isNotBlank()) colIndexFromRef(ref) else nextCol
                nextCol = colIdx + 1

                val cellType = cellElem.getAttribute("t")
                val value = when (cellType) {
                    "inlineStr" -> {
                        val sb = StringBuilder()
                        val children = cellElem.childNodes
                        for (k in 0 until children.length) {
                            val ch = children.item(k) as? Element ?: continue
                            if (localName(ch) == "is") collectTextExcludingPhonetic(ch, sb)
                        }
                        sb.toString()
                    }
                    "s" -> {
                        val rawIdx = firstChildText(cellElem, "v")?.trim()?.toIntOrNull()
                        if (rawIdx != null && rawIdx in sharedStrings.indices) sharedStrings[rawIdx] else ""
                    }
                    "b" -> if (firstChildText(cellElem, "v") == "1") "TRUE" else "FALSE"
                    else -> firstChildText(cellElem, "v").orEmpty()
                }.trim()

                rowCells[colIdx] = value
            }

            if (rowCells.isNotEmpty()) {
                val maxCol = rowCells.keys.maxOrNull() ?: 0
                val rowList = (0..maxCol).map { rowCells[it].orEmpty() }
                if (rowList.any { it.isNotBlank() }) {
                    rows.add(rowList)
                }
            }
        }
        return rows
    }

    private fun firstChildText(elem: Element, targetLocalName: String): String? {
        val children = elem.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            if (localName(child) == targetLocalName) {
                return child.textContent
            }
        }
        return null
    }

    private fun localName(elem: Element): String {
        val raw = elem.tagName
        return raw.substringAfter(':')
    }

    private fun parseXmlDocument(xmlBytes: ByteArray): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            try {
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            } catch (_: Exception) {
                // Ignore if parser does not support this feature
            }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
    }

    private fun parseCsv(bytes: ByteArray): ImportPreview {
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            return ImportPreview(emptyList(), 0, -1, ".csv", "File CSV không có dữ liệu.")
        }
        val delimiter = detectCsvDelimiter(lines.take(5))
        val rows = lines.map { splitCsvLine(it, delimiter) }.filter { row -> row.any { it.isNotBlank() } }
        return convertRowsToPreview(rows, ".csv")
    }

    private fun detectCsvDelimiter(sampleLines: List<String>): Char {
        val commas = sampleLines.sumOf { line -> line.count { it == ',' } }
        val semis = sampleLines.sumOf { line -> line.count { it == ';' } }
        val tabs = sampleLines.sumOf { line -> line.count { it == '\t' } }
        return when {
            tabs > commas && tabs > semis -> '\t'
            semis > commas -> ';'
            else -> ','
        }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    cells.add(current.toString().trim())
                    current.setLength(0)
                }
                else -> current.append(c)
            }
            i++
        }
        cells.add(current.toString().trim())
        return cells
    }

    private fun convertRowsToPreview(rows: List<List<String>>, format: String): ImportPreview {
        if (rows.isEmpty()) {
            return ImportPreview(emptyList(), 0, -1, format, "Không tìm thấy dòng dữ liệu nào.")
        }

        // Scan first 10 rows to locate the best header row
        var bestHeaderIdx = -1
        var bestMapping = emptyMap<FieldKey, Int>()
        val scanLimit = minOf(10, rows.size)
        for (i in 0 until scanLimit) {
            val mapping = matchHeaders(rows[i])
            if (mapping.size > bestMapping.size && mapping.containsKey(FieldKey.FULL_NAME)) {
                bestMapping = mapping
                bestHeaderIdx = i
            }
        }

        if (bestHeaderIdx == -1 || !bestMapping.containsKey(FieldKey.FULL_NAME)) {
            return ImportPreview(
                emptyList(),
                rows.size,
                -1,
                format,
                "Không tìm thấy cột 'Họ và tên'. Hãy tải file Excel mẫu chuẩn trong ứng dụng để xem đúng định dạng."
            )
        }

        val parsed = mutableListOf<ChildRecord>()
        var skipped = 0

        for (r in (bestHeaderIdx + 1) until rows.size) {
            val row = rows[r]
            val name = row.cellAt(bestMapping[FieldKey.FULL_NAME])
            if (name.isBlank() || name.equals("họ và tên", ignoreCase = true) || name.equals("tổng cộng", ignoreCase = true)) {
                skipped++
                continue
            }

            val rawDob = row.cellAt(bestMapping[FieldKey.DOB])
            val rawYear = row.cellAt(bestMapping[FieldKey.BIRTH_YEAR])
            val dob = normalizeDateInput(rawDob).ifEmpty { normalizeDateInput(rawYear) }
            val age = calculateAge(dob)

            val rawLevel = row.cellAt(bestMapping[FieldKey.LEVEL])
            val level = EducationLevel.fromRaw(rawLevel) ?: EducationLevel.fromAge(age)

            val rawVillage = row.cellAt(bestMapping[FieldKey.OLD_VILLAGE])
            val oldVillage = if (rawVillage.isNotBlank()) VillageOption.normalize(rawVillage) else VillageOption.SAM_1.label

            val record = ChildRecord(
                fullName = name.take(100),
                dateOfBirth = dob,
                gender = normalizeGender(row.cellAt(bestMapping[FieldKey.GENDER])),
                className = row.cellAt(bestMapping[FieldKey.CLASS_NAME]).take(40),
                educationLevel = level.name,
                fatherName = row.cellAt(bestMapping[FieldKey.FATHER]).take(100),
                motherName = row.cellAt(bestMapping[FieldKey.MOTHER]).take(100),
                parentPhone = normalizePhoneInput(row.cellAt(bestMapping[FieldKey.PHONE])),
                oldVillage = oldVillage,
                currentAddress = row.cellAt(bestMapping[FieldKey.CURRENT_ADDRESS]).take(200),
                notes = row.cellAt(bestMapping[FieldKey.NOTES]).take(300),
            )
            parsed.add(record)
        }

        return ImportPreview(
            records = parsed,
            skippedRows = skipped,
            headerRowIndex = bestHeaderIdx,
            fileFormat = format,
            errorMessage = if (parsed.isEmpty()) "Không có bản ghi hợp lệ nào sau dòng tiêu đề." else null,
        )
    }

    private fun matchHeaders(headerRow: List<String>): Map<FieldKey, Int> {
        val map = mutableMapOf<FieldKey, Int>()
        headerRow.forEachIndexed { idx, rawHeader ->
            val norm = normalizeText(rawHeader)
            if (norm.isEmpty()) return@forEachIndexed
            val key = when {
                norm == "stt" || norm == "so thu tu" -> null
                norm.contains("ten bo") || norm.contains("ten cha") || norm.contains("ho ten bo") || norm.contains("ho ten cha") || norm == "bo" || norm == "cha" -> FieldKey.FATHER
                norm.contains("ten me") || norm.contains("ho ten me") || norm == "me" -> FieldKey.MOTHER
                norm.contains("ho va ten") || norm.contains("ho ten") || norm == "ten" || norm.contains("ten tre") || norm.contains("ten be") || norm.contains("hoc sinh") || norm == "full name" -> FieldKey.FULL_NAME
                norm.contains("ngay sinh") || norm.contains("sinh ngay") || norm == "dob" || norm == "ngaysinh" -> FieldKey.DOB
                norm.contains("nam sinh") || norm == "namsinh" -> FieldKey.BIRTH_YEAR
                norm.contains("gioi tinh") || norm == "gt" || norm == "phai" || norm == "gender" -> FieldKey.GENDER
                norm.contains("khoi") || norm.contains("cap hoc") || norm.contains("bac hoc") || norm.contains("truong") -> FieldKey.LEVEL
                norm.contains("lop") || norm == "class" -> FieldKey.CLASS_NAME
                norm.contains("sdt") || norm.contains("dien thoai") || norm.contains("phone") || norm.contains("so dt") || norm.contains("lien he") -> FieldKey.PHONE
                norm.contains("dia chi cu") || norm.contains("thon") || norm.contains("xom cu") || norm.contains("khu vuc") || norm.contains("ban") -> FieldKey.OLD_VILLAGE
                norm.contains("dia chi") || norm.contains("noi o") || norm.contains("address") || norm.contains("cu tru") -> FieldKey.CURRENT_ADDRESS
                norm.contains("ghi chu") || norm == "note" || norm == "notes" -> FieldKey.NOTES
                else -> null
            }
            if (key != null && !map.containsKey(key)) {
                map[key] = idx
            }
        }
        return map
    }

    private fun List<String>.cellAt(index: Int?): String =
        if (index != null && index in indices) this[index].trim() else ""

    private fun colIndexFromRef(ref: String): Int {
        var result = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                result = result * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                result = result * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return result - 1
    }
}
