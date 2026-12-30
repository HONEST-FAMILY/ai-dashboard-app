package com.honestfamily.dashboard.wear

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneErrandTest {
    private fun asked(body: String?, quick: Boolean) = JSONObject(PhoneErrand.open(PhoneErrand.ask("POST", "/fitness/live", "secret", "watch", body, quick)))

    @Test
    fun asksWithEverythingThePhoneNeeds() {
        val errand = asked("{\"slot\":\"수영\"}", true)
        assertEquals(setOf("method", "path", "token", "agent", "body", "quick"), errand.keys().asSequence().toSet())
        assertEquals("{\"slot\":\"수영\"}", errand.getString("body"))
        assertTrue(errand.getBoolean("quick"))
        assertTrue(asked(null, false).isNull("body"))
    }

    @Test
    fun readsWhatThePhoneBrings() {
        val answer = PhoneErrand.read(PhoneErrand.pack("{\"code\":200,\"body\":\"{\\\"data\\\":{}}\"}"))!!
        assertEquals(200, answer.code)
        assertEquals("{\"data\":{}}", answer.body)
        assertNull(PhoneErrand.read(PhoneErrand.pack("{\"code\":-1,\"body\":null}"))!!.body)
    }

    @Test
    fun brokenAnswerIsIgnored() {
        assertNull(PhoneErrand.read(null))
        assertNull(PhoneErrand.read(ByteArray(0)))
        assertNull(PhoneErrand.read("{}".toByteArray()))
        assertNull(PhoneErrand.read(PhoneErrand.pack("{}")))
    }
}
