package com.aksharlens.data.settings

import java.security.SecureRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentPasswordTest {
    @Test fun theSamePasswordOpens() {
        val stored = ParentPassword.create("mango42")
        assertTrue(ParentPassword.matches("mango42", stored))
    }

    @Test fun anyOtherPasswordDoesNot() {
        val stored = ParentPassword.create("mango42")
        listOf("", "mango4", "Mango42", "mango42 ", "1234").forEach { assertFalse(it, ParentPassword.matches(it, stored)) }
    }

    @Test fun thePasswordItselfIsNeverStored() {
        val stored = ParentPassword.create("mango42")
        assertFalse(stored.hash.contains("mango"))
        assertFalse(stored.salt.contains("mango"))
    }

    @Test fun eachPasswordGetsItsOwnSalt() {
        val a = ParentPassword.create("1234", SecureRandom())
        val b = ParentPassword.create("1234", SecureRandom())
        assertNotEquals(a.salt, b.salt)
        assertNotEquals(a.hash, b.hash)
        assertTrue(ParentPassword.matches("1234", a))
        assertTrue(ParentPassword.matches("1234", b))
    }

    @Test fun brokenStoredValuesNeverOpen() {
        assertFalse(ParentPassword.matches("1234", ParentPassword.Stored("not base64 !!", "x")))
        assertFalse(ParentPassword.matches("1234", ParentPassword.Stored("", "")))
    }

    @Test fun newPasswordNeedsFourCharactersTypedTwiceTheSame() {
        assertEquals(ParentPassword.Problem.TOO_SHORT, ParentPassword.check("123", "123"))
        assertEquals(ParentPassword.Problem.NOT_THE_SAME, ParentPassword.check("1234", "1235"))
        assertNull(ParentPassword.check("1234", "1234"))
    }
}
