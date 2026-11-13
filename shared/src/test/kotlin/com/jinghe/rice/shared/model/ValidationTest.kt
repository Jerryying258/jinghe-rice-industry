package com.jinghe.rice.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ValidationTest {
    @Test
    fun `customer identity and merchant password rules`() {
        assertTrue(Validation.name("王").valid)
        assertTrue(Validation.phone("13800138000").valid)
        assertFalse(Validation.phone("1380013800").valid)
        assertFalse(Validation.password("12345678").valid)
        assertTrue(Validation.password("Jinghe-2026").valid)
    }

    @Test
    fun `money formatting never uses floating point`() {
        assertEquals("¥49.90", Validation.formatMoney(4990))
        assertEquals("¥0.05", Validation.formatMoney(5))
        assertEquals("¥1234.00", Validation.formatMoney(123400))
    }
}
