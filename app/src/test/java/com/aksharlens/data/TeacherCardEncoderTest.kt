package com.aksharlens.data

import com.aksharlens.core.contracts.ChildProfile
import com.aksharlens.core.contracts.ReadingProfile
import com.aksharlens.core.contracts.Strength
import com.aksharlens.core.contracts.SupportArea
import com.aksharlens.core.contracts.TeacherCard
import com.aksharlens.core.contracts.TeacherCardEncoder
import com.aksharlens.data.qr.PlainTextTeacherCardEncoder
import com.aksharlens.data.qr.QrMatrix
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TESTING §1.4: <= 300 chars, "Not a diagnosis", no age or surname; QR decodes to the same text. */
class TeacherCardEncoderTest {
    private val encoder = PlainTextTeacherCardEncoder()

    private fun profile(name: String = "Aarav Sharma", areas: List<SupportArea> = SupportArea.entries.toList()) = ReadingProfile(
        child = ChildProfile(firstName = name, age = 7, classLabel = "Class 2"),
        strengths = listOf(Strength.FIRST_SOUNDS, Strength.ENGLISH_SHORT_VOWELS, Strength.RHYME),
        supportAreas = areas,
        latestScreening = null,
        trickyWords = listOf("किताब"),
        updatedAtMs = 0,
    )

    @Test fun fitsNotesAndHidesAgeAndSurname() {
        val text = encoder.encode(encoder.toCard(profile()))
        assertTrue(text.length <= TeacherCardEncoder.MAX_CHARS)
        assertTrue(text.contains("Not a diagnosis"))
        assertTrue(text.contains("Aarav"))
        assertFalse(text.contains("Sharma"))
        assertFalse(text.contains("7"))
        assertFalse(text.contains("http"))
        assertTrue(text.contains("Class 2"))
    }

    @Test fun usesThreeTipsAndFillsWithGeneralTips() {
        assertEquals(3, encoder.toCard(profile()).tips.size)
        val none = encoder.toCard(profile(areas = emptyList()))
        assertEquals(PlainTextTeacherCardEncoder.GENERAL_TIPS, none.tips)
        assertEquals(2, none.strengths.size)
    }

    @Test fun longContentDropsWholeLinesAndKeepsTheNote() {
        val card = TeacherCard("Aarav", "Class 2", listOf("a".repeat(120), "b".repeat(120), "c".repeat(120)), listOf("x".repeat(80)))
        val text = encoder.encode(card)
        assertTrue(text.length <= TeacherCardEncoder.MAX_CHARS)
        assertTrue(text.endsWith(card.note))
        assertFalse(text.contains("x".repeat(80)))
    }

    @Test fun qrDecodesOfflineToTheSameText() {
        val text = encoder.encode(encoder.toCard(profile()))
        val m = QrMatrix.encode(text)
        val scale = 4
        val quiet = 4 * scale
        val px = m.size * scale + quiet * 2
        val pixels = IntArray(px * px) { 0xFFFFFFFF.toInt() }
        for (y in 0 until m.size) for (x in 0 until m.size) if (m[x, y]) {
            for (dy in 0 until scale) for (dx in 0 until scale) pixels[(quiet + y * scale + dy) * px + quiet + x * scale + dx] = 0xFF000000.toInt()
        }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(px, px, pixels)))
        val decoded = QRCodeReader().decode(bitmap, mapOf(DecodeHintType.CHARACTER_SET to "UTF-8")).text
        assertEquals(text, decoded)
    }
}
