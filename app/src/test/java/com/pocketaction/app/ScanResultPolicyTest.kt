package com.pocketaction.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanResultPolicyTest {
    @Test
    fun selectsFirstNonBlankBarcodeValue() {
        assertEquals(
            "https://example.test",
            ScanResultPolicy.firstUsableBarcode(listOf(null, "", "https://example.test", "later"))
        )
    }

    @Test
    fun returnsNullWhenNoBarcodeHasAValue() {
        assertNull(ScanResultPolicy.firstUsableBarcode(listOf(null, "", "  ")))
    }

    @Test
    fun acceptsTextAtMinimumLength() {
        assertTrue(ScanResultPolicy.isUsableText("Text"))
    }

    @Test
    fun rejectsBlankOrTooShortText() {
        assertFalse(ScanResultPolicy.isUsableText(""))
        assertFalse(ScanResultPolicy.isUsableText("   "))
        assertFalse(ScanResultPolicy.isUsableText("abc"))
    }
}
