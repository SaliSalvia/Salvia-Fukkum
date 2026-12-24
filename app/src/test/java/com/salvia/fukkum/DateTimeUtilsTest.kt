package com.salvia.fukkum

import com.salvia.fukkum.utils.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DateTimeUtilsTest {

    @Test
    fun emptyText_isSingleGsmSegment() {
        val info = DateTimeUtils.calculateSmsSegments("")
        assertEquals(0, info.length)
        assertEquals(1, info.segments)
        assertEquals(160, info.perSegmentLimit)
        assertFalse(info.isUnicode)
    }

    @Test
    fun longEnglishText_splitsAt153PerSegment() {
        val text = "A".repeat(161)
        val info = DateTimeUtils.calculateSmsSegments(text)
        assertEquals(161, info.length)
        assertEquals(2, info.segments)
        assertEquals(153, info.perSegmentLimit)
        assertFalse(info.isUnicode)
    }

    @Test
    fun persianText_usesUnicode70Limit() {
        val info = DateTimeUtils.calculateSmsSegments("سلام دنیا")
        assertTrue(info.isUnicode)
        assertEquals(1, info.segments)
        assertEquals(70, info.perSegmentLimit)
    }

    @Test
    fun longPersianText_splitsAt67PerSegment() {
        val text = "س".repeat(75)
        val info = DateTimeUtils.calculateSmsSegments(text)
        assertTrue(info.isUnicode)
        assertEquals(2, info.segments)
        assertEquals(67, info.perSegmentLimit)
    }

    @Test
    fun avatarInitial_handlesLettersDigitsAndBlank() {
        assertEquals("S", DateTimeUtils.avatarInitial("salvia"))
        assertEquals("#", DateTimeUtils.avatarInitial("09120001122"))
        assertEquals("?", DateTimeUtils.avatarInitial("   "))
    }
}
