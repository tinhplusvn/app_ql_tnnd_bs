package com.example.excel

import com.example.data.ChildRecord
import com.example.data.EducationLevel
import com.example.data.VillageOption
import com.example.data.calculateAge
import com.example.data.normalizeDateInput
import com.example.data.normalizeGender
import com.example.data.normalizePhoneInput
import com.example.data.normalizeText
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.Calendar
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

enum class ImportField(
    val label: String,
    val required: Boolean = false,
) {
    FULL_NAME("Họ và tên *", required = true),
    DOB("Ngày sinh"),
    BIRTH_YEAR("Năm sinh"),
    AGE("Tuổi (nếu thiếu ngày sinh)"),
    GENDER("Giới tính"),
    EDUCATION_LEVEL("Khối học"),
    CLASS_NAME("Lớp học"),
    FATHER_NAME("Tên bố"),
    MOTHER_NAME("Tên mẹ"),
    PARENT_PHONE("SĐT phụ huynh"),
    OLD_VILLAGE("Địa chỉ cũ (Thôn)"),
    CURRENT_ADDRESS("Địa chỉ hiện tại"),
    NOTES("Ghi chú"),
}

data class ParsedSheet(
    val name: String,
    val rows: List<List<String>>,
    val originalRowNumbers: List<Int>,
) {
    val maxColumns: Int
        get() = rows.maxOfOrNull { it.size } ?: 0
}

data class ParsedWorkbook(
    val fileName: String,
    val fileFormat: String,
    val sheets: List<ParsedSheet>,
    val errorMessage: String? = null,
)

data class ColumnDescriptor(
    val index: Int,
    val letter: String,
    val headerLabel: String,
    val sampleValue: String,
)

data class ImportMappingConfig(
    val sheetIndex: Int = 0,
    val headerRowIndex: Int = 0,
    val mergeTwoHeaderRows: Boolean = false,
    val fieldMapping: Map<ImportField, Int> = emptyMap(),
    val keepExtraColumnsInNotes: Boolean = true,
)

data class ImportPreview(
    val records: List<ChildRecord>,
    val skippedRows: Int,
    val headerRowIndex: Int,
    val fileFormat: String,
    val errorMessage: String? = null,
    val extraColumnNames: List<String> = emptyList(),
)

object ExcelImporter {

    fun colIndexToLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    fun parseStream(inputStream: InputStream, fileName: String? = null): ImportPreview {
        val workbook = parseWorkbook(inputStream, fileName)
        if (workbook.errorMessage != null && workbook.sheets.isEmpty()) {
            return ImportPreview(emptyList(), 0, -1, workbook.fileFormat, workbook.errorMessage)
        }
        val firstSheet = workbook.sheets.firstOrNull()
            ?: return ImportPreview(emptyList(), 0, -1, workbook.fileFormat, "Không tìm thấy trang tính dữ liệu.")
        val config = suggestMappingConfig(workbook, 0)
        return buildPreview(workbook, config)
    }

    fun parseWorkbook(inputStream: InputStream, fileName: String? = null): ParsedWorkbook {
        val displayName = fileName?.substringAfterLast('/')?.substringAfterLast(':')?.ifBlank { "file_nhap" } ?: "file_nhap"
        val bytes = try {
            inputStream.readBytes()
        } catch (e: Exception) {
            return ParsedWorkbook(displayName, "Không xác định", emptyList(), "Không đọc được nội dung file: ${e.localizedMessage}")
        }

        if (bytes.isEmpty()) {
            return ParsedWorkbook(displayName, "Trống", emptyList(), "File đã chọn đang trống.")
        }

        val isZip = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte())

        val isLegacyXls = bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() &&
            bytes[1] == 0xCF.toByte()

        if (isLegacyXls) {
            return ParsedWorkbook(
                displayName,
                ".xls",
                emptyList(),
                "Định dạng Excel cũ (.xls) chưa được hỗ trợ. Vui lòng mở file bằng Excel/Google Sheets và lưu lại dưới dạng .xlsx hoặc .csv."
            )
        }

        return if (isZip || displayName.endsWith(".xlsx", ignoreCase = true)) {
            parseXlsxWorkbook(bytes, displayName)
        } else {
            parseCsvWorkbook(bytes, displayName)
        }
    }

    fun suggestMappingConfig(workbook: ParsedWorkbook, sheetIndex: Int): ImportMappingConfig {
        val sheet = workbook.sheets.getOrNull(sheetIndex) ?: return ImportMappingConfig(sheetIndex = sheetIndex)
        val rows = sheet.rows
        if (rows.isEmpty()) return ImportMappingConfig(sheetIndex = sheetIndex)

        var bestHeaderIdx = 0
        var bestScore = -1
        var bestMergeTwo = false
        var bestMapping = emptyMap<ImportField, Int>()

        val scanLimit = minOf(15, rows.size)
        for (i in 0 until scanLimit) {
            val singleLabels = buildHeaderLabels(rows, i, mergeTwoRows = false)
            val singleMap = matchHeaders(singleLabels)
            val singleScore = scoreMapping(singleMap, rows[i])
            if (singleScore > bestScore) {
                bestScore = singleScore
                bestHeaderIdx = i
                bestMergeTwo = false
                bestMapping = singleMap
            }

            if (i + 1 < rows.size) {
                val mergedLabels = buildHeaderLabels(rows, i + 1, mergeTwoRows = true)
                val mergedMap = matchHeaders(mergedLabels)
                val mergedScore = scoreMapping(mergedMap, rows[i + 1])
                // Only prefer 2-row merged header if it actually detects strictly more fields
                if (mergedMap.size > singleMap.size + 1 && mergedScore > bestScore) {
                    bestScore = mergedScore
                    bestHeaderIdx = i + 1
                    bestMergeTwo = true
                    bestMapping = mergedMap
                }
            }
        }

        return ImportMappingConfig(
            sheetIndex = sheetIndex,
            headerRowIndex = bestHeaderIdx,
            mergeTwoHeaderRows = bestMergeTwo,
            fieldMapping = bestMapping,
            keepExtraColumnsInNotes = true,
        )
    }

    fun suggestMappingForRow(
        sheet: ParsedSheet,
        headerRowIndex: Int,
        mergeTwoRows: Boolean,
    ): Map<ImportField, Int> {
        val labels = buildHeaderLabels(sheet.rows, headerRowIndex, mergeTwoRows)
        return matchHeaders(labels)
    }

    fun describeColumns(sheet: ParsedSheet, headerRowIndex: Int, mergeTwoRows: Boolean): List<ColumnDescriptor> {
        if (sheet.rows.isEmpty()) return emptyList()
        val maxCols = sheet.maxColumns
        val headers = buildHeaderLabels(sheet.rows, headerRowIndex, mergeTwoRows)
        val firstDataRow = sheet.rows.getOrNull(headerRowIndex + 1)
        val secondDataRow = sheet.rows.getOrNull(headerRowIndex + 2)

        return (0 until maxCols).map { col ->
            val h = headers.getOrNull(col)?.trim().orEmpty()
            val sample = firstDataRow?.getOrNull(col)?.trim()?.takeIf { it.isNotBlank() }
                ?: secondDataRow?.getOrNull(col)?.trim().orEmpty()
            ColumnDescriptor(
                index = col,
                letter = colIndexToLetter(col),
                headerLabel = if (h.isNotBlank()) h else "Cột ${colIndexToLetter(col)}",
                sampleValue = sample,
            )
        }
    }

    fun buildHeaderLabels(rows: List<List<String>>, headerRowIndex: Int, mergeTwoRows: Boolean): List<String> {
        val maxCols = rows.maxOfOrNull { it.size } ?: 0
        val mainRow = rows.getOrNull(headerRowIndex).orEmpty()
        val prevRow = if (mergeTwoRows && headerRowIndex > 0) rows.getOrNull(headerRowIndex - 1).orEmpty() else emptyList()

        // Forward-fill parent header for merged Excel cells in prevRow
        var lastParent = ""
        return (0 until maxCols).map { col ->
            val parentRaw = prevRow.getOrNull(col)?.trim().orEmpty()
            if (parentRaw.isNotBlank()) lastParent = parentRaw
            val childRaw = mainRow.getOrNull(col)?.trim().orEmpty()
            when {
                mergeTwoRows && lastParent.isNotBlank() && childRaw.isNotBlank() && !lastParent.equals(childRaw, ignoreCase = true) ->
                    "$lastParent - $childRaw"
                childRaw.isNotBlank() -> childRaw
                mergeTwoRows && lastParent.isNotBlank() -> lastParent
                else -> ""
            }
        }
    }

    fun buildPreview(workbook: ParsedWorkbook, config: ImportMappingConfig): ImportPreview {
        val sheet = workbook.sheets.getOrNull(config.sheetIndex)
            ?: return ImportPreview(emptyList(), 0, -1, workbook.fileFormat, "Không tìm thấy trang tính đã chọn.")
        val rows = sheet.rows
        val headerIdx = config.headerRowIndex.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        val mapping = config.fieldMapping

        if (!mapping.containsKey(ImportField.FULL_NAME)) {
            return ImportPreview(
                emptyList(),
                0,
                headerIdx,
                workbook.fileFormat,
                "Vui lòng chọn cột tương ứng với 'Họ và tên' trước khi nhập.",
            )
        }

        val headerLabels = buildHeaderLabels(rows, headerIdx, config.mergeTwoHeaderRows)
        val mappedIndices = mapping.values.toSet()

        // Identify unmapped non-STT columns to preserve in notes
        val extraColumns = mutableListOf<Pair<Int, String>>()
        if (config.keepExtraColumnsInNotes) {
            headerLabels.forEachIndexed { col, rawLabel ->
                if (col !in mappedIndices) {
                    val norm = normalizeText(rawLabel)
                    val isStt = norm == "stt" || norm == "so thu tu" || norm == "tt" || norm == "no" || norm == "#"
                    if (!isStt && rawLabel.isNotBlank()) {
                        extraColumns.add(col to rawLabel)
                    }
                }
            }
        }

        val parsed = mutableListOf<ChildRecord>()
        var skipped = 0
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)

        for (r in (headerIdx + 1) until rows.size) {
            val row = rows[r]
            val name = cleanNumericString(row.cellAt(mapping[ImportField.FULL_NAME]))
            val normName = normalizeText(name)
            if (
                name.isBlank() ||
                normName == "ho va ten" ||
                normName == "ho ten" ||
                normName == "tong cong" ||
                normName == "tong" ||
                normName == "cong"
            ) {
                skipped++
                continue
            }

            val rawDob = cleanNumericString(row.cellAt(mapping[ImportField.DOB]))
            val rawYear = cleanNumericString(row.cellAt(mapping[ImportField.BIRTH_YEAR]))
            val rawAge = cleanNumericString(row.cellAt(mapping[ImportField.AGE]))

            var dob = normalizeDateInput(rawDob).ifEmpty { normalizeDateInput(rawYear) }
            if (dob.isEmpty() && rawAge.isNotBlank()) {
                val parsedAge = rawAge.toDoubleOrNull()?.toInt()
                if (parsedAge != null && parsedAge in 0..25) {
                    dob = (currentYear - parsedAge).toString()
                }
            }

            val age = calculateAge(dob)
            val rawLevel = cleanNumericString(row.cellAt(mapping[ImportField.EDUCATION_LEVEL]))
            val level = EducationLevel.fromRaw(rawLevel) ?: EducationLevel.fromAge(age)

            val rawVillage = cleanNumericString(row.cellAt(mapping[ImportField.OLD_VILLAGE]))
            val oldVillage = if (rawVillage.isNotBlank()) {
                VillageOption.normalize(rawVillage)
            } else {
                VillageOption.SAM_1.label
            }

            val baseNote = cleanNumericString(row.cellAt(mapping[ImportField.NOTES]))
            val extrasText = if (config.keepExtraColumnsInNotes) {
                extraColumns.mapNotNull { (col, label) ->
                    val v = cleanNumericString(row.getOrNull(col).orEmpty())
                    if (v.isNotBlank()) "$label: $v" else null
                }.joinToString(" | ")
            } else {
                ""
            }
            val combinedNotes = listOf(baseNote, extrasText)
                .filter { it.isNotBlank() }
                .joinToString(" | ")
                .take(300)

            val record = ChildRecord(
                fullName = name.take(100),
                dateOfBirth = dob,
                gender = normalizeGender(row.cellAt(mapping[ImportField.GENDER])),
                className = cleanNumericString(row.cellAt(mapping[ImportField.CLASS_NAME])).take(40),
                educationLevel = level.name,
                fatherName = cleanNumericString(row.cellAt(mapping[ImportField.FATHER_NAME])).take(100),
                motherName = cleanNumericString(row.cellAt(mapping[ImportField.MOTHER_NAME])).take(100),
                parentPhone = normalizePhoneInput(row.cellAt(mapping[ImportField.PARENT_PHONE])),
                oldVillage = oldVillage,
                currentAddress = cleanNumericString(row.cellAt(mapping[ImportField.CURRENT_ADDRESS])).take(200),
                notes = combinedNotes,
            )
            parsed.add(record)
        }

        return ImportPreview(
            records = parsed,
            skippedRows = skipped,
            headerRowIndex = headerIdx,
            fileFormat = workbook.fileFormat,
            errorMessage = if (parsed.isEmpty()) "Không tìm thấy dòng dữ liệu hợp lệ nào sau dòng tiêu đề đã chọn." else null,
            extraColumnNames = extraColumns.map { it.second },
        )
    }

    private fun parseXlsxWorkbook(bytes: ByteArray, fileName: String): ParsedWorkbook {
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
            val sheetInfos = resolveAllWorksheets(entries)
            if (sheetInfos.isEmpty()) {
                return ParsedWorkbook(fileName, ".xlsx", emptyList(), "Không tìm thấy trang tính dữ liệu trong file Excel.")
            }

            val parsedSheets = sheetInfos.mapNotNull { (sheetName, sheetBytes) ->
                val (rows, rowNums) = parseWorksheetRows(sheetBytes, sharedStrings)
                if (rows.isEmpty()) null else ParsedSheet(sheetName, rows, rowNums)
            }

            if (parsedSheets.isEmpty()) {
                return ParsedWorkbook(fileName, ".xlsx", emptyList(), "Tất cả trang tính trong file Excel đều trống.")
            }

            ParsedWorkbook(fileName = fileName, fileFormat = ".xlsx", sheets = parsedSheets)
        } catch (e: Exception) {
            ParsedWorkbook(fileName, ".xlsx", emptyList(), "Không thể đọc file Excel (.xlsx): ${e.localizedMessage ?: "lỗi định dạng"}")
        }
    }

    private fun resolveAllWorksheets(entries: Map<String, ByteArray>): List<Pair<String, ByteArray>> {
        val workbookBytes = entries["xl/workbook.xml"]
        val relsBytes = entries["xl/_rels/workbook.xml.rels"]
        val result = mutableListOf<Pair<String, ByteArray>>()

        if (workbookBytes != null && relsBytes != null) {
            val relTargets = parseAllRelTargets(relsBytes)
            val sheets = parseSheetDefs(workbookBytes)
            for ((name, relId) in sheets) {
                val target = relTargets[relId] ?: continue
                val normalizedTarget = when {
                    target.startsWith("/") -> target.removePrefix("/")
                    target.startsWith("xl/") -> target
                    else -> "xl/$target"
                }.lowercase()
                val sheetBytes = entries[normalizedTarget]
                if (sheetBytes != null) {
                    result.add(name to sheetBytes)
                }
            }
        }

        if (result.isEmpty()) {
            entries.entries
                .filter { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }
                .sortedBy { it.key }
                .forEachIndexed { idx, entry ->
                    result.add("Trang ${idx + 1}" to entry.value)
                }
        }
        return result
    }

    private fun parseSheetDefs(xmlBytes: ByteArray): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val doc = parseXmlDocument(xmlBytes)
        val nodes = doc.getElementsByTagName("*")
        for (i in 0 until nodes.length) {
            val node = nodes.item(i) as? Element ?: continue
            if (localName(node) == "sheet") {
                val name = node.getAttribute("name").ifBlank { "Trang ${list.size + 1}" }
                var relId = ""
                val attrs = node.attributes
                for (a in 0 until attrs.length) {
                    val attr = attrs.item(a)
                    if (attr.nodeName == "r:id" || attr.nodeName == "id") {
                        relId = attr.nodeValue.orEmpty()
                        break
                    }
                }
                if (relId.isNotBlank()) list.add(name to relId)
            }
        }
        return list
    }

    private fun parseAllRelTargets(xmlBytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val doc = parseXmlDocument(xmlBytes)
        val nodes = doc.getElementsByTagName("*")
        for (i in 0 until nodes.length) {
            val elem = nodes.item(i) as? Element ?: continue
            if (localName(elem) == "Relationship") {
                val id = elem.getAttribute("Id")
                val target = elem.getAttribute("Target")
                if (id.isNotBlank() && target.isNotBlank()) map[id] = target
            }
        }
        return map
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
                when (localName(child)) {
                    "rPh" -> continue
                    "t" -> out.append(child.textContent ?: "")
                    else -> collectTextExcludingPhonetic(child, out)
                }
            }
        }
    }

    private fun parseWorksheetRows(
        xmlBytes: ByteArray,
        sharedStrings: List<String>,
    ): Pair<List<List<String>>, List<Int>> {
        val rows = mutableListOf<List<String>>()
        val rowNums = mutableListOf<Int>()
        val doc = parseXmlDocument(xmlBytes)
        val allNodes = doc.getElementsByTagName("*")

        var globalMaxCol = 0
        val tempRows = mutableListOf<Triple<Int, Map<Int, String>, Int>>()

        for (i in 0 until allNodes.length) {
            val rowElem = allNodes.item(i) as? Element ?: continue
            if (localName(rowElem) != "row") continue

            val origRowNum = rowElem.getAttribute("r").toIntOrNull() ?: (tempRows.size + 1)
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

                if (value.isNotBlank()) {
                    rowCells[colIdx] = value
                }
            }

            if (rowCells.isNotEmpty()) {
                val maxCol = rowCells.keys.maxOrNull() ?: 0
                if (maxCol > globalMaxCol) globalMaxCol = maxCol
                tempRows.add(Triple(origRowNum, rowCells, maxCol))
            }
        }

        tempRows.forEach { (origRowNum, cellMap, _) ->
            rows.add((0..globalMaxCol).map { cellMap[it].orEmpty() })
            rowNums.add(origRowNum)
        }
        return rows to rowNums
    }

    private fun parseCsvWorkbook(bytes: ByteArray, fileName: String): ParsedWorkbook {
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            return ParsedWorkbook(fileName, ".csv", emptyList(), "File CSV không có dữ liệu.")
        }
        val delimiter = detectCsvDelimiter(lines.take(5))
        val rawRows = lines.map { splitCsvLine(it, delimiter) }.filter { row -> row.any { it.isNotBlank() } }
        val maxCol = rawRows.maxOfOrNull { it.size } ?: 0
        val paddedRows = rawRows.map { r -> if (r.size < maxCol) r + List(maxCol - r.size) { "" } else r }
        val rowNums = paddedRows.indices.map { it + 1 }
        return ParsedWorkbook(
            fileName = fileName,
            fileFormat = ".csv",
            sheets = listOf(ParsedSheet("Dữ liệu CSV", paddedRows, rowNums)),
        )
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

    private fun scoreMapping(mapping: Map<ImportField, Int>, headerRow: List<String>): Int {
        var score = mapping.size * 10
        if (mapping.containsKey(ImportField.FULL_NAME)) score += 30
        if (mapping.containsKey(ImportField.DOB) || mapping.containsKey(ImportField.BIRTH_YEAR)) score += 10
        val nonEmpty = headerRow.count { it.isNotBlank() }
        score += nonEmpty
        return score
    }

    private fun matchHeaders(headerLabels: List<String>): Map<ImportField, Int> {
        val map = mutableMapOf<ImportField, Int>()
        headerLabels.forEachIndexed { idx, rawHeader ->
            val norm = normalizeText(rawHeader)
            if (norm.isEmpty()) return@forEachIndexed
            val key = when {
                norm == "stt" || norm == "tt" || norm == "so thu tu" || norm == "no" || norm == "#" -> null
                norm.contains("ten bo") || norm.contains("ten cha") || norm.contains("ho ten bo") ||
                    norm.contains("ho ten cha") || norm.contains("con ong") || norm == "bo" ||
                    norm == "cha" || norm.contains("phu huynh - bo") || norm.contains("father") -> ImportField.FATHER_NAME
                norm.contains("ten me") || norm.contains("ho ten me") || norm.contains("con ba") ||
                    norm == "me" || norm.contains("phu huynh - me") || norm.contains("mother") -> ImportField.MOTHER_NAME
                norm.contains("ho va ten") || norm.contains("ho & ten") || norm.contains("ho ten") ||
                    norm.contains("ten tre") || norm.contains("ten be") || norm.contains("ten con") ||
                    norm.contains("ten em") || norm.contains("hoc sinh") || norm == "ten" ||
                    norm == "full name" || norm == "fullname" || norm == "name" -> ImportField.FULL_NAME
                norm.contains("ngay sinh") || norm.contains("ngay thang nam sinh") ||
                    norm.contains("sinh ngay") || norm == "dob" || norm == "ngaysinh" || norm == "ntns" -> ImportField.DOB
                norm.contains("nam sinh") || norm == "namsinh" || norm == "year" -> ImportField.BIRTH_YEAR
                norm == "tuoi" || norm == "so tuoi" || norm == "age" -> ImportField.AGE
                norm.contains("gioi tinh") || norm == "gt" || norm == "phai" || norm == "nam/nu" || norm == "gender" || norm == "sex" -> ImportField.GENDER
                norm.contains("khoi") || norm.contains("cap hoc") || norm.contains("bac hoc") || norm == "cap" || norm == "level" -> ImportField.EDUCATION_LEVEL
                norm.contains("lop") || norm == "class" -> ImportField.CLASS_NAME
                norm.contains("sdt") || norm.contains("dien thoai") || norm.contains("so dt") ||
                    norm.contains("phone") || norm.contains("lien he") || norm.contains("lien lac") ||
                    norm.contains("di dong") || norm.contains("zalo") || norm == "dt" -> ImportField.PARENT_PHONE
                norm.contains("dia chi cu") || norm.contains("thon") || norm.contains("xom") ||
                    norm.contains("ban cu") || norm.contains("khu vuc") || norm == "ban" || norm == "ap" -> ImportField.OLD_VILLAGE
                norm.contains("dia chi") || norm.contains("noi o") || norm.contains("cho o") ||
                    norm.contains("cu tru") || norm.contains("thuong tru") || norm.contains("tam tru") ||
                    norm == "dc" || norm == "hktt" || norm == "address" -> ImportField.CURRENT_ADDRESS
                norm.contains("ghi chu") || norm == "note" || norm == "notes" || norm.contains("nhan xet") || norm.contains("hoan canh") -> ImportField.NOTES
                else -> null
            }
            if (key != null && !map.containsKey(key)) {
                map[key] = idx
            }
        }
        return map
    }

    private fun cleanNumericString(raw: String): String {
        val trimmed = raw.trim()
        return if (Regex("^\\d+\\.0+$").matches(trimmed)) {
            trimmed.substringBefore('.')
        } else {
            trimmed
        }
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

    private fun localName(elem: Element): String = elem.tagName.substringAfter(':')

    private fun parseXmlDocument(xmlBytes: ByteArray): Document {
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
