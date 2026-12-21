package com.travellog.app

import com.travellog.app.data.local.CountryEntity
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripCountryEntity
import com.travellog.app.data.local.TripDayCountryEntity
import com.travellog.app.data.local.TripEntity
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.domain.DocxDiaryExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class DocxDiaryExporterTest {

    private fun sampleTrip(): TripWithCountries {
        val trip = TripEntity(
            id = 42L,
            name = "Kyoto & Osaka <Winter> \"2026\" 'Test'",
            startDate = "2026-12-20",
            endDate = "2026-12-21"
        )
        val jp = CountryEntity(
            code = "JP",
            name = "Japan & Islands",
            currencyCode = "JPY",
            currencyName = "Japanese yen",
            currencySymbol = "¥",
            flagEmoji = "🇯🇵",
            updatedAtEpochMs = 0L
        )
        val hk = CountryEntity(
            code = "HK",
            name = "Hong Kong <SAR>",
            currencyCode = "HKD",
            currencyName = "Hong Kong dollar",
            currencySymbol = "HK$",
            flagEmoji = "🇭🇰",
            updatedAtEpochMs = 0L
        )
        return TripWithCountries(
            trip = trip,
            countries = listOf(jp, hk),
            countryLinks = listOf(
                TripCountryEntity(tripId = 42L, countryCode = "JP", sortOrder = 0),
                TripCountryEntity(tripId = 42L, countryCode = "HK", sortOrder = 1)
            ),
            dayCountryLinks = listOf(
                TripDayCountryEntity(tripId = 42L, localDate = "2026-12-20", countryCode = "JP", sortOrder = 0)
            )
        )
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, String> {
        val entries = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
            }
        }
        return entries
    }

    private fun parseXml(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun singleDayExportProducesValidZipAndWellFormedXmlWithEscapedCharacters() {
        val trip = sampleTrip()
        val expenses = listOf(
            ExpenseEntity(
                id = 1L,
                tripId = 42L,
                localDate = "2026-12-20",
                localTime = "12:15",
                capturedZoneId = "Asia/Tokyo",
                capturedUtcOffset = "+09:00",
                amount = 1850.0,
                currencyCode = "JPY",
                purpose = "Ramen & Gyoza <Extra Spicy> \"Combo\" 'Lunch'",
                category = "FOOD",
                rateToHomeCurrency = 0.052,
                homeCurrencyCode = "HKD"
            )
        )
        val diaryText = "Visited Kiyomizu-dera & Fushimi Inari.\nNote: 5 < 10 && 10 > 5 with \"quotes\" & 'apostrophes'\u0007!"

        val doc = DocxDiaryExporter.buildSingleDayDocument(
            tripWithCountries = trip,
            dayNumber = 1,
            isoDate = "2026-12-20",
            diaryText = diaryText,
            dayExpenses = expenses,
            homeCurrencyCode = "HKD",
            usdRates = mapOf("JPY" to 150.0, "HKD" to 7.8)
        )
        val bytes = DocxDiaryExporter.exportToBytes(doc)
        assertTrue("Expected non-empty .docx byte array", bytes.isNotEmpty())

        val entries = readZipEntries(bytes)
        val requiredEntries = listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "word/_rels/document.xml.rels",
            "word/styles.xml",
            "word/document.xml"
        )
        for (name in requiredEntries) {
            assertTrue("Missing required OOXML entry: $name", entries.containsKey(name))
            val parsed = parseXml(entries.getValue(name))
            assertNotNull("Failed to parse XML entry: $name", parsed.documentElement)
        }

        val documentXmlRaw = entries.getValue("word/document.xml")
        assertTrue(documentXmlRaw.contains("&amp;"))
        assertTrue(documentXmlRaw.contains("&lt;"))
        assertTrue(documentXmlRaw.contains("&gt;"))
        assertTrue(documentXmlRaw.contains("&quot;"))
        assertTrue(documentXmlRaw.contains("&apos;"))
        assertTrue("Expected OOXML expense table", documentXmlRaw.contains("<w:tbl>"))
        assertFalse("Control char should be stripped", documentXmlRaw.contains('\u0007'))

        val parsedDoc = parseXml(documentXmlRaw)
        val fullText = parsedDoc.documentElement.textContent
        assertTrue(fullText.contains("Kyoto & Osaka <Winter> \"2026\" 'Test'"))
        assertTrue(fullText.contains("Japan & Islands"))
        assertTrue(fullText.contains("Visited Kiyomizu-dera & Fushimi Inari."))
        assertTrue(fullText.contains("Note: 5 < 10 && 10 > 5 with \"quotes\" & 'apostrophes'!"))
        assertTrue(fullText.contains("Ramen & Gyoza <Extra Spicy> \"Combo\" 'Lunch'"))
        assertTrue(fullText.contains("Food"))
        assertTrue(fullText.contains("12:15"))
        assertTrue(fullText.contains("JPY"))
        assertTrue(fullText.contains("HKD"))
    }

    @Test
    fun fullTripExportIncludesAllDaysAndExpenses() {
        val trip = sampleTrip()
        val diaries = mapOf(
            "2026-12-20" to "Day one arrived in Kyoto.",
            "2026-12-21" to "Day two street food in Osaka."
        )
        val expenses = listOf(
            ExpenseEntity(
                id = 1L,
                tripId = 42L,
                localDate = "2026-12-20",
                localTime = "09:00",
                capturedZoneId = "Asia/Tokyo",
                capturedUtcOffset = "+09:00",
                amount = 2900.0,
                currencyCode = "JPY",
                purpose = "Haruka Express",
                category = "TRANSIT",
                rateToHomeCurrency = 0.052,
                homeCurrencyCode = "HKD"
            ),
            ExpenseEntity(
                id = 2L,
                tripId = 42L,
                localDate = "2026-12-21",
                localTime = "19:30",
                capturedZoneId = "Asia/Tokyo",
                capturedUtcOffset = "+09:00",
                amount = 1200.0,
                currencyCode = "JPY",
                purpose = "Takoyaki & Okonomiyaki",
                category = "FOOD",
                rateToHomeCurrency = 0.052,
                homeCurrencyCode = "HKD"
            ),
            // Out-of-range expense should be excluded from full trip export
            ExpenseEntity(
                id = 3L,
                tripId = 42L,
                localDate = "2026-12-25",
                localTime = "10:00",
                capturedZoneId = "Asia/Tokyo",
                capturedUtcOffset = "+09:00",
                amount = 9999.0,
                currencyCode = "JPY",
                purpose = "OutOfRangeItem",
                category = "OTHER",
                rateToHomeCurrency = 0.052,
                homeCurrencyCode = "HKD"
            )
        )

        val doc = DocxDiaryExporter.buildFullTripDocument(
            tripWithCountries = trip,
            diariesByDate = diaries,
            tripExpenses = expenses,
            homeCurrencyCode = "HKD",
            usdRates = mapOf("JPY" to 150.0, "HKD" to 7.8)
        )
        val entries = readZipEntries(DocxDiaryExporter.exportToBytes(doc))
        val parsedDoc = parseXml(entries.getValue("word/document.xml"))
        val fullText = parsedDoc.documentElement.textContent

        assertTrue(fullText.contains("Full Trip Travel Diary"))
        assertTrue(fullText.contains("Day 01"))
        assertTrue(fullText.contains("Day 02"))
        assertTrue(fullText.contains("Day one arrived in Kyoto."))
        assertTrue(fullText.contains("Day two street food in Osaka."))
        assertTrue(fullText.contains("Haruka Express"))
        assertTrue(fullText.contains("Takoyaki & Okonomiyaki"))
        assertFalse(fullText.contains("OutOfRangeItem"))
        assertTrue(fullText.contains("Countries/Regions:"))
    }

    @Test
    fun suggestedFileNameSanitizesTitleAndFormatsDates() {
        assertEquals(
            "TravelLog_Kyoto_Osaka_2026_2026-12-20.docx",
            DocxDiaryExporter.suggestedFileName("Kyoto & Osaka: 2026!", dayDate = "2026-12-20")
        )
        assertEquals(
            "TravelLog_Trip_2026-12-20_to_2026-12-25.docx",
            DocxDiaryExporter.suggestedFileName("   ///   ", startDate = "2026-12-20", endDate = "2026-12-25")
        )
    }

    @Test
    fun escapeXmlHandlesAllSpecialAndControlCharacters() {
        val raw = "a&b<c>d\"e'f\u0000\u0008\u001Fg"
        assertEquals("a&amp;b&lt;c&gt;d&quot;e&apos;fg", DocxDiaryExporter.escapeXml(raw))
    }
}
