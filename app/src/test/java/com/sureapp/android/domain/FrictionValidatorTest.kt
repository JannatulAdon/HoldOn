package com.sureapp.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FrictionValidatorTest {

    @Test
    fun `generateGibberish creates grouped text of requested raw length`() {
        val eight = FrictionValidator.generateGibberish(8, Random(42))
        assertEquals(8, eight.replace("-", "").length)
        assertTrue(eight.contains("-"))

        val ten = FrictionValidator.generateGibberish(10, Random(42))
        assertEquals(10, ten.replace("-", "").length)
        assertFalse(ten.endsWith("-"))

        assertEquals("", FrictionValidator.generateGibberish(0))
    }

    @Test
    fun `generateGibberish avoids ambiguous characters`() {
        val sample = (1..20).joinToString("") {
            FrictionValidator.generateGibberish(10, Random(it))
        }
        assertFalse(sample.contains('0'))
        assertFalse(sample.contains('O'))
        assertFalse(sample.contains('1'))
        assertFalse(sample.contains('I'))
        assertFalse(sample.contains('L'))
    }

    @Test
    fun `isGibberishMatch ignores case hyphens and spaces`() {
        assertTrue(FrictionValidator.isGibberishMatch("K7X9-M4PQ", "k7x9m4pq"))
        assertTrue(FrictionValidator.isGibberishMatch("K7X-M4P-9Q2R", " k7x m4p 9q2r "))
        assertFalse(FrictionValidator.isGibberishMatch("K7X9-M4PQ", "K7X9-M4PR"))
        assertFalse(FrictionValidator.isGibberishMatch("", ""))
    }

    @Test
    fun `validateReason rejects short or spammy inputs`() {
        assertFalse(FrictionValidator.validateReason("too short", 15).isValid)
        assertFalse(FrictionValidator.validateReason("aaaaaaaaaaaaaaa", 15).isValid)
        assertFalse(FrictionValidator.validateReason("abcabcabcabcabc", 15).isValid)
        assertFalse(FrictionValidator.validateReason("123123123123123", 15).isValid)
        assertFalse(FrictionValidator.validateReason("abcdefghijklmnop", 15).isValid) // single word
    }

    @Test
    fun `validateReason accepts genuine multi-word reasons`() {
        val res = FrictionValidator.validateReason("  Check midterm exam room schedule  ", 15)
        assertTrue(res.isValid)
        assertEquals("Check midterm exam room schedule", res.normalizedText)
    }
}
