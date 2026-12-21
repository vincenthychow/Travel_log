package com.travellog.app.domain

import com.travellog.app.data.local.ExpenseCategory
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripWithCountries
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class DocxExpenseItem(
    val localTime: String,
    val purpose: String,
    val categoryLabel: String,
    val originalAmountLabel: String,
    val homeAmountLabel: String
)

data class DocxDaySection(
    val heading: String,
    val isoDate: String,
    val locations: List<String>,
    val diaryText: String,
    val expenses: List<DocxExpenseItem>,
    val daySubtotalHomeLabel: String?
)

data class DocxDiaryDocument(
    val tripTitle: String,
    val dateRangeLabel: String,
    val locationsSummary: List<String>,
    val homeCurrencyCode: String,
    val totalSpendingHomeLabel: String?,
    val isSingleDay: Boolean,
    val days: List<DocxDaySection>
)

/**
 * Pure-Kotlin OOXML (.docx) diary exporter backed solely by [ZipOutputStream].
 * Produces valid WordprocessingML archives with zero third-party Office dependencies
 * and zero Android framework imports so it is directly unit-testable on the JVM.
 */
object DocxDiaryExporter {
    const val DOCX_MIME_TYPE =
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    private const val XML_HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"

    /**
     * Escapes XML special characters and strips control characters disallowed in XML 1.0.
     */
    fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            val code = ch.code
            val allowedControl = ch == '\t' || ch == '\n' || ch == '\r'
            if ((code < 0x20 && !allowedControl) || code == 0xFFFE || code == 0xFFFF) {
                continue
            }
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Builds a safe default `.docx` filename, e.g.:
     * - Single day: `TravelLog_Kyoto_Winter_2026-12-20.docx`
     * - Full trip:  `TravelLog_Kyoto_Winter_2026-12-20_to_2026-12-25.docx`
     */
    fun suggestedFileName(
        tripTitle: String,
        dayDate: String? = null,
        startDate: String? = null,
        endDate: String? = null
    ): String {
        val sanitizedTitle = tripTitle
            .trim()
            .replace(Regex("[^\\p{L}\\p{N}]+"), "_")
            .trim('_')
            .take(40)
            .ifEmpty { "Trip" }

        val datePart = when {
            !dayDate.isNullOrBlank() -> dayDate.trim().replace(Regex("[^0-9\\-]"), "")
            !startDate.isNullOrBlank() && !endDate.isNullOrBlank() -> {
                val s = startDate.trim().replace(Regex("[^0-9\\-]"), "")
                val e = endDate.trim().replace(Regex("[^0-9\\-]"), "")
                if (s == e) s else "${s}_to_${e}"
            }
            !startDate.isNullOrBlank() -> startDate.trim().replace(Regex("[^0-9\\-]"), "")
            else -> "FullTrip"
        }.ifEmpty { "FullTrip" }

        return "TravelLog_${sanitizedTitle}_${datePart}.docx"
    }

    fun buildSingleDayDocument(
        tripWithCountries: TripWithCountries,
        dayNumber: Int,
        isoDate: String,
        diaryText: String,
        dayExpenses: List<ExpenseEntity>,
        homeCurrencyCode: String,
        usdRates: Map<String, Double>
    ): DocxDiaryDocument {
        val trip = tripWithCountries.trip
        val effectiveLocations = tripWithCountries.effectiveCountriesForDay(isoDate).map { it.name }
        val sortedExpenses = dayExpenses.sortedWith(compareBy({ it.localTime }, { it.id }))
        val dayTotalHome = CurrencyConverter.sumExpensesInHome(
            sortedExpenses,
            homeCurrencyCode,
            usdRates
        )
        val expenseItems = sortedExpenses.map { exp ->
            exp.toDocxItem(homeCurrencyCode, usdRates)
        }
        val daySubtotalLabel = if (sortedExpenses.isNotEmpty()) {
            CurrencyConverter.formatAmount(dayTotalHome, homeCurrencyCode, includeCode = true)
        } else {
            null
        }
        val heading = "Day ${dayNumber.toString().padStart(2, '0')} — ${TimezoneClock.formatFullDate(isoDate)}"

        return DocxDiaryDocument(
            tripTitle = trip.name,
            dateRangeLabel = TimezoneClock.formatFullDate(isoDate),
            locationsSummary = effectiveLocations,
            homeCurrencyCode = homeCurrencyCode,
            totalSpendingHomeLabel = daySubtotalLabel,
            isSingleDay = true,
            days = listOf(
                DocxDaySection(
                    heading = heading,
                    isoDate = isoDate,
                    locations = effectiveLocations,
                    diaryText = diaryText,
                    expenses = expenseItems,
                    daySubtotalHomeLabel = daySubtotalLabel
                )
            )
        )
    }

    fun buildFullTripDocument(
        tripWithCountries: TripWithCountries,
        diariesByDate: Map<String, String>,
        tripExpenses: List<ExpenseEntity>,
        homeCurrencyCode: String,
        usdRates: Map<String, Double>
    ): DocxDiaryDocument {
        val trip = tripWithCountries.trip
        val inRangeExpenses = TripExpenseFilter.inRange(tripExpenses, trip.startDate, trip.endDate)
        val expensesByDay = inRangeExpenses.groupBy { it.localDate }
        val days = TimezoneClock.tripDaysBetween(trip.startDate, trip.endDate)

        val grandTotalHome = CurrencyConverter.sumExpensesInHome(
            inRangeExpenses,
            homeCurrencyCode,
            usdRates
        )
        val grandTotalLabel = if (inRangeExpenses.isNotEmpty()) {
            CurrencyConverter.formatAmount(grandTotalHome, homeCurrencyCode, includeCode = true)
        } else {
            null
        }

        val daySections = days.mapIndexed { idx, isoDate ->
            val dayExpenses = expensesByDay[isoDate].orEmpty()
                .sortedWith(compareBy({ it.localTime }, { it.id }))
            val dayTotalHome = CurrencyConverter.sumExpensesInHome(
                dayExpenses,
                homeCurrencyCode,
                usdRates
            )
            val daySubtotalLabel = if (dayExpenses.isNotEmpty()) {
                CurrencyConverter.formatAmount(dayTotalHome, homeCurrencyCode, includeCode = true)
            } else {
                null
            }
            DocxDaySection(
                heading = "Day ${(idx + 1).toString().padStart(2, '0')} — ${TimezoneClock.formatFullDate(isoDate)}",
                isoDate = isoDate,
                locations = tripWithCountries.countriesForDay(isoDate).map { it.name },
                diaryText = diariesByDate[isoDate].orEmpty(),
                expenses = dayExpenses.map { it.toDocxItem(homeCurrencyCode, usdRates) },
                daySubtotalHomeLabel = daySubtotalLabel
            )
        }

        return DocxDiaryDocument(
            tripTitle = trip.name,
            dateRangeLabel = TimezoneClock.formatDateRange(trip.startDate, trip.endDate),
            locationsSummary = tripWithCountries.orderedCountries.map { it.name },
            homeCurrencyCode = homeCurrencyCode,
            totalSpendingHomeLabel = grandTotalLabel,
            isSingleDay = false,
            days = daySections
        )
    }

    fun exportToBytes(document: DocxDiaryDocument): ByteArray {
        val baos = ByteArrayOutputStream(8192)
        writeToStream(document, baos)
        return baos.toByteArray()
    }

    fun writeToStream(document: DocxDiaryDocument, outputStream: OutputStream) {
        ZipOutputStream(outputStream).use { zos ->
            writeZipTextEntry(zos, "[Content_Types].xml", buildContentTypesXml())
            writeZipTextEntry(zos, "_rels/.rels", buildRootRelsXml())
            writeZipTextEntry(zos, "word/_rels/document.xml.rels", buildDocumentRelsXml())
            writeZipTextEntry(zos, "word/styles.xml", buildStylesXml())
            writeZipTextEntry(zos, "word/document.xml", buildDocumentXml(document))
        }
    }

    private fun writeZipTextEntry(zos: ZipOutputStream, entryName: String, content: String) {
        val entry = ZipEntry(entryName)
        zos.putNextEntry(entry)
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun ExpenseEntity.toDocxItem(
        homeCurrencyCode: String,
        usdRates: Map<String, Double>
    ): DocxExpenseItem {
        val homeAmt = CurrencyConverter.expenseHomeAmount(
            amount = amount,
            currencyCode = currencyCode,
            savedRateToHome = rateToHomeCurrency,
            savedHomeCurrencyCode = this.homeCurrencyCode,
            displayHomeCurrencyCode = homeCurrencyCode,
            usdRates = usdRates
        )
        val catLabel = runCatching {
            category?.let { ExpenseCategory.valueOf(it).label }
        }.getOrNull() ?: "Other"
        return DocxExpenseItem(
            localTime = localTime,
            purpose = purpose,
            categoryLabel = catLabel,
            originalAmountLabel = CurrencyConverter.formatAmount(
                amount,
                currencyCode,
                includeCode = true
            ),
            homeAmountLabel = CurrencyConverter.formatAmount(
                homeAmt,
                homeCurrencyCode,
                includeCode = true
            )
        )
    }

    private fun buildContentTypesXml(): String = buildString {
        append(XML_HEADER)
        append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        append("<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>")
        append("<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>")
        append("</Types>")
    }

    private fun buildRootRelsXml(): String = buildString {
        append(XML_HEADER)
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        append("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>")
        append("</Relationships>")
    }

    private fun buildDocumentRelsXml(): String = buildString {
        append(XML_HEADER)
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        append("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
        append("</Relationships>")
    }

    private fun buildStylesXml(): String = buildString {
        append(XML_HEADER)
        append("<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">")
        append("<w:docDefaults><w:rPrDefault><w:rPr>")
        append("<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/>")
        append("<w:sz w:val=\"22\"/><w:szCs w:val=\"22\"/>")
        append("<w:color w:val=\"241D18\"/>")
        append("</w:rPr></w:rPrDefault></w:docDefaults>")

        // Normal
        append("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\">")
        append("<w:name w:val=\"Normal\"/>")
        append("<w:pPr><w:spacing w:after=\"100\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>")
        append("</w:style>")

        // Title
        append("<w:style w:type=\"paragraph\" w:styleId=\"Title\">")
        append("<w:name w:val=\"Title\"/><w:basedOn w:val=\"Normal\"/>")
        append("<w:pPr><w:spacing w:before=\"0\" w:after=\"80\"/></w:pPr>")
        append("<w:rPr><w:b/><w:color w:val=\"B85437\"/><w:sz w:val=\"44\"/><w:szCs w:val=\"44\"/></w:rPr>")
        append("</w:style>")

        // Subtitle
        append("<w:style w:type=\"paragraph\" w:styleId=\"Subtitle\">")
        append("<w:name w:val=\"Subtitle\"/><w:basedOn w:val=\"Normal\"/>")
        append("<w:pPr><w:spacing w:before=\"0\" w:after=\"160\"/></w:pPr>")
        append("<w:rPr><w:i/><w:color w:val=\"6B5E54\"/><w:sz w:val=\"22\"/><w:szCs w:val=\"22\"/></w:rPr>")
        append("</w:style>")

        // Heading1
        append("<w:style w:type=\"paragraph\" w:styleId=\"Heading1\">")
        append("<w:name w:val=\"heading 1\"/><w:basedOn w:val=\"Normal\"/>")
        append("<w:pPr><w:keepNext/><w:spacing w:before=\"280\" w:after=\"100\"/>")
        append("<w:pBdr><w:bottom w:val=\"single\" w:sz=\"8\" w:space=\"4\" w:color=\"E2D3C5\"/></w:pBdr></w:pPr>")
        append("<w:rPr><w:b/><w:color w:val=\"B85437\"/><w:sz w:val=\"28\"/><w:szCs w:val=\"28\"/></w:rPr>")
        append("</w:style>")

        // Heading2
        append("<w:style w:type=\"paragraph\" w:styleId=\"Heading2\">")
        append("<w:name w:val=\"heading 2\"/><w:basedOn w:val=\"Normal\"/>")
        append("<w:pPr><w:keepNext/><w:spacing w:before=\"180\" w:after=\"60\"/></w:pPr>")
        append("<w:rPr><w:b/><w:color w:val=\"4A3F37\"/><w:sz w:val=\"23\"/><w:szCs w:val=\"23\"/></w:rPr>")
        append("</w:style>")

        append("</w:styles>")
    }

    private fun buildDocumentXml(doc: DocxDiaryDocument): String = buildString {
        append(XML_HEADER)
        append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">")
        append("<w:body>")

        // Title
        appendStyledParagraph(doc.tripTitle, styleId = "Title")

        // Subtitle / Metadata
        val scopeLabel = if (doc.isSingleDay) "Daily Travel Diary" else "Full Trip Travel Diary"
        appendStyledParagraph("$scopeLabel · ${doc.dateRangeLabel}", styleId = "Subtitle")

        if (doc.locationsSummary.isNotEmpty()) {
            appendLabelValueParagraph("Countries/Regions: ", doc.locationsSummary.joinToString(", "))
        }
        if (!doc.totalSpendingHomeLabel.isNullOrBlank()) {
            val totalLabel = if (doc.isSingleDay) {
                "Day Total (${doc.homeCurrencyCode}): "
            } else {
                "Trip Total (${doc.homeCurrencyCode}): "
            }
            appendLabelValueParagraph(totalLabel, doc.totalSpendingHomeLabel)
        }

        // Day Sections
        for (day in doc.days) {
            appendStyledParagraph(day.heading, styleId = "Heading1")

            if (day.locations.isNotEmpty()) {
                appendLabelValueParagraph("Countries/Regions: ", day.locations.joinToString(", "))
            }

            appendStyledParagraph("Diary Notes", styleId = "Heading2")
            val trimmedDiary = day.diaryText.replace("\r\n", "\n").replace("\r", "\n").trim()
            if (trimmedDiary.isEmpty()) {
                appendMutedParagraph("No diary notes recorded for this day.")
            } else {
                trimmedDiary.split('\n').forEach { line ->
                    appendPlainParagraph(line)
                }
            }

            appendStyledParagraph("Expenses", styleId = "Heading2")
            if (day.expenses.isEmpty()) {
                appendMutedParagraph("No expenses recorded for this day.")
            } else {
                appendExpensesTable(
                    expenses = day.expenses,
                    homeCurrencyCode = doc.homeCurrencyCode,
                    subtotalHomeLabel = day.daySubtotalHomeLabel
                )
            }
        }

        // Footer note
        append("<w:p><w:pPr><w:spacing w:before=\"320\" w:after=\"0\"/></w:pPr>")
        append("<w:r><w:rPr><w:i/><w:color w:val=\"8A7D72\"/><w:sz w:val=\"18\"/><w:szCs w:val=\"18\"/></w:rPr>")
        append("<w:t xml:space=\"preserve\">")
        append(escapeXml("Exported from Travel Log"))
        append("</w:t></w:r></w:p>")

        // Page layout section properties (A4 portrait with clean margins)
        append("<w:sectPr>")
        append("<w:pgSz w:w=\"11906\" w:h=\"16838\"/>")
        append("<w:pgMar w:top=\"1134\" w:right=\"1134\" w:bottom=\"1134\" w:left=\"1134\" w:header=\"567\" w:footer=\"567\" w:gutter=\"0\"/>")
        append("</w:sectPr>")

        append("</w:body></w:document>")
    }

    private fun StringBuilder.appendStyledParagraph(text: String, styleId: String) {
        append("<w:p><w:pPr><w:pStyle w:val=\"$styleId\"/></w:pPr>")
        append("<w:r><w:t xml:space=\"preserve\">")
        append(escapeXml(text))
        append("</w:t></w:r></w:p>")
    }

    private fun StringBuilder.appendPlainParagraph(text: String) {
        append("<w:p><w:r><w:t xml:space=\"preserve\">")
        append(escapeXml(text))
        append("</w:t></w:r></w:p>")
    }

    private fun StringBuilder.appendMutedParagraph(text: String) {
        append("<w:p><w:r><w:rPr><w:i/><w:color w:val=\"7D7065\"/></w:rPr>")
        append("<w:t xml:space=\"preserve\">")
        append(escapeXml(text))
        append("</w:t></w:r></w:p>")
    }

    private fun StringBuilder.appendLabelValueParagraph(label: String, value: String) {
        append("<w:p><w:pPr><w:spacing w:after=\"60\"/></w:pPr>")
        append("<w:r><w:rPr><w:b/><w:color w:val=\"4A3F37\"/></w:rPr>")
        append("<w:t xml:space=\"preserve\">")
        append(escapeXml(label))
        append("</w:t></w:r>")
        append("<w:r><w:t xml:space=\"preserve\">")
        append(escapeXml(value))
        append("</w:t></w:r></w:p>")
    }

    private fun StringBuilder.appendExpensesTable(
        expenses: List<DocxExpenseItem>,
        homeCurrencyCode: String,
        subtotalHomeLabel: String?
    ) {
        val colWidths = intArrayOf(1100, 3400, 1400, 1869, 1869) // sum = 9638 dxa (A4 printable width)
        append("<w:tbl>")
        append("<w:tblPr>")
        append("<w:tblW w:w=\"9638\" w:type=\"dxa\"/>")
        append("<w:tblBorders>")
        append("<w:top w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"D6C6B8\"/>")
        append("<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"E5D8CC\"/>")
        append("<w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"D6C6B8\"/>")
        append("<w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"E5D8CC\"/>")
        append("<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"E5D8CC\"/>")
        append("<w:insideV w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"EFE5DC\"/>")
        append("</w:tblBorders>")
        append("<w:tblCellMar>")
        append("<w:top w:w=\"80\" w:type=\"dxa\"/>")
        append("<w:left w:w=\"110\" w:type=\"dxa\"/>")
        append("<w:bottom w:w=\"80\" w:type=\"dxa\"/>")
        append("<w:right w:w=\"110\" w:type=\"dxa\"/>")
        append("</w:tblCellMar>")
        append("</w:tblPr>")

        append("<w:tblGrid>")
        colWidths.forEach { w -> append("<w:gridCol w:w=\"$w\"/>") }
        append("</w:tblGrid>")

        // Header row
        append("<w:tr><w:trPr><w:tblHeader/></w:trPr>")
        val headers = listOf("Time", "Purpose", "Category", "Amount", "Home ($homeCurrencyCode)")
        headers.forEachIndexed { idx, label ->
            appendTableCell(
                text = label,
                widthDxa = colWidths[idx],
                bold = true,
                fillHex = "F4ECE4",
                textColorHex = "3E342C",
                alignRight = idx >= 3
            )
        }
        append("</w:tr>")

        // Expense rows
        expenses.forEachIndexed { rowIdx, item ->
            val fill = if (rowIdx % 2 == 1) "FAF6F2" else null
            append("<w:tr>")
            appendTableCell(item.localTime, colWidths[0], fillHex = fill)
            appendTableCell(item.purpose, colWidths[1], fillHex = fill)
            appendTableCell(item.categoryLabel, colWidths[2], fillHex = fill)
            appendTableCell(item.originalAmountLabel, colWidths[3], fillHex = fill, alignRight = true)
            appendTableCell(item.homeAmountLabel, colWidths[4], fillHex = fill, alignRight = true)
            append("</w:tr>")
        }

        // Subtotal row
        if (!subtotalHomeLabel.isNullOrBlank()) {
            append("<w:tr>")
            append("<w:tc><w:tcPr><w:tcW w:w=\"${colWidths[0] + colWidths[1] + colWidths[2] + colWidths[3]}\" w:type=\"dxa\"/>")
            append("<w:gridSpan w:val=\"4\"/><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F4ECE4\"/></w:tcPr>")
            append("<w:p><w:pPr><w:jc w:val=\"right\"/><w:spacing w:after=\"0\"/></w:pPr>")
            append("<w:r><w:rPr><w:b/><w:color w:val=\"3E342C\"/><w:sz w:val=\"20\"/><w:szCs w:val=\"20\"/></w:rPr>")
            append("<w:t xml:space=\"preserve\">")
            append(escapeXml("Day Subtotal ($homeCurrencyCode)"))
            append("</w:t></w:r></w:p></w:tc>")
            appendTableCell(
                text = subtotalHomeLabel,
                widthDxa = colWidths[4],
                bold = true,
                fillHex = "F4ECE4",
                textColorHex = "B85437",
                alignRight = true
            )
            append("</w:tr>")
        }

        append("</w:tbl>")
    }

    private fun StringBuilder.appendTableCell(
        text: String,
        widthDxa: Int,
        bold: Boolean = false,
        fillHex: String? = null,
        textColorHex: String = "241D18",
        alignRight: Boolean = false
    ) {
        append("<w:tc><w:tcPr><w:tcW w:w=\"$widthDxa\" w:type=\"dxa\"/>")
        if (fillHex != null) {
            append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$fillHex\"/>")
        }
        append("</w:tcPr>")
        append("<w:p><w:pPr>")
        if (alignRight) {
            append("<w:jc w:val=\"right\"/>")
        }
        append("<w:spacing w:after=\"0\"/></w:pPr>")
        append("<w:r><w:rPr>")
        if (bold) append("<w:b/>")
        append("<w:color w:val=\"$textColorHex\"/><w:sz w:val=\"20\"/><w:szCs w:val=\"20\"/>")
        append("</w:rPr><w:t xml:space=\"preserve\">")
        append(escapeXml(text))
        append("</w:t></w:r></w:p></w:tc>")
    }
}
