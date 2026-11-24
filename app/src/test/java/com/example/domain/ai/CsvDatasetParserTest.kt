package com.example.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CsvDatasetParserTest {
    @Test
    fun parsesQuotedCommasAndEscapedQuotes() {
        val dataset = CsvDatasetParser.parse(
            "name,description\nCoffee,\"Ground, medium\"\nTea,\"Said \"\"fresh\"\"\""
        )
        assertEquals(listOf("name", "description"), dataset.headers)
        assertEquals("Ground, medium", dataset.rows[0]["description"])
        assertEquals("Said \"fresh\"", dataset.rows[1]["description"])
    }

    @Test
    fun parsesNewlinesInsideQuotedFieldsAndCrLf() {
        val dataset = CsvDatasetParser.parse("name,note\r\nA,\"line one\nline two\"\r\n")
        assertEquals("line one\nline two", dataset.rows.single()["note"])
    }

    @Test
    fun normalizesBlankAndDuplicateHeadersAndPadsShortRows() {
        val dataset = CsvDatasetParser.parse("item,item,\nPen,Blue\n")
        assertEquals(listOf("item", "item (2)", "Column 3"), dataset.headers)
        assertEquals("", dataset.rows.single()["Column 3"])
    }

    @Test
    fun rejectsUnterminatedQuotes() {
        assertThrows(IllegalArgumentException::class.java) {
            CsvDatasetParser.parse("name,note\nA,\"unfinished")
        }
    }

    @Test
    fun rejectsOversizedDataset() {
        assertThrows(IllegalArgumentException::class.java) {
            CsvDatasetParser.parse("a\n12345", maxChars = 3)
        }
    }
}
