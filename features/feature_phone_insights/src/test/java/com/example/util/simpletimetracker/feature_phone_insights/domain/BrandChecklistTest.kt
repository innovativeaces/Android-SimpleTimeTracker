package com.example.util.simpletimetracker.feature_phone_insights.domain

import com.example.util.simpletimetracker.feature_phone_insights.permissions.BrandChecklists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandChecklistTest {

    @Test
    fun `manufacturers map to their checklist`() {
        assertTrue(BrandChecklists.forManufacturer("Xiaomi").brandName.startsWith("Xiaomi"))
        assertTrue(BrandChecklists.forManufacturer("realme").brandName.startsWith("Oppo"))
        assertTrue(BrandChecklists.forManufacturer("vivo").brandName.startsWith("Vivo"))
        assertEquals("Samsung", BrandChecklists.forManufacturer("samsung").brandName)
        assertEquals("Your phone", BrandChecklists.forManufacturer("Pixel").brandName)
    }
}
