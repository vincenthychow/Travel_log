package com.travellog.app.domain

import java.util.Locale

object DiaryDateMatcher {
    private val SUPPORTED_EXTENSIONS = setOf("md", "txt", "docx")
    private val EDITABLE_EXTENSIONS = setOf("md", "txt")

    fun datePatternsFor(isoDate: String): List<String> {
        val compact = isoDate.replace("-", "")
        val underscored = isoDate.replace("-", "_")
        return listOf(isoDate, compact, underscored)
    }

    fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").lowercase(Locale.US)

    fun isSupportedDiaryFile(fileName: String): Boolean =
        extensionOf(fileName) in SUPPORTED_EXTENSIONS

    fun isEditableTextFile(fileName: String): Boolean =
        extensionOf(fileName) in EDITABLE_EXTENSIONS

    fun isDocxFile(fileName: String): Boolean =
        extensionOf(fileName) == "docx"

    fun matchesDate(fileName: String, isoDate: String): Boolean {
        if (!isSupportedDiaryFile(fileName)) return false
        val base = fileName.substringBeforeLast('.')
        return datePatternsFor(isoDate).any { pattern ->
            base.contains(pattern, ignoreCase = true)
        }
    }

    fun defaultNewDiaryFileName(isoDate: String): String = "$isoDate.md"
}
