package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Test

class ListenBrainzTokenTest {
    @Test fun copiedUuidKeepsItsHyphens() {
        val token = "95accc50-d0db-4f26-aa60-eb9f36db3ed9"
        assertEquals(token, cleanListenBrainzToken(token))
        assertEquals(token, cleanListenBrainzToken("\uFEFF  Token \"$token\"\n"))
        assertEquals(token, cleanListenBrainzToken("$token\u200B"))
    }
}
