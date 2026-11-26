package com.forge.workout.data.coaching

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteTokenParserTest {

    @Test
    fun extractsFromCustomSchemeUri() {
        assertEquals(
            "AbCdEfGh123456_xy",
            InviteTokenParser.extractToken("com.forge.workout://invite/AbCdEfGh123456_xy"),
        )
        assertEquals(
            "AbCdEfGh123456_xy",
            InviteTokenParser.extractToken("com.forge.workout://invite?token=AbCdEfGh123456_xy"),
        )
    }

    @Test
    fun extractsFromWebInviteUrl() {
        assertEquals(
            "tok_1234567890abcd",
            InviteTokenParser.extractToken("https://setcounter.app/invite/tok_1234567890abcd?utm=copy"),
        )
        assertEquals(
            "tok_1234567890abcd",
            InviteTokenParser.extractToken("https://setcounter.app/#/invite/tok_1234567890abcd"),
        )
    }

    @Test
    fun acceptsRawTokenAndRejectsInvalidInputs() {
        assertEquals(
            "AbCdEfGh1234567890",
            InviteTokenParser.extractToken("  AbCdEfGh1234567890  "),
        )
        assertNull(InviteTokenParser.extractToken(""))
        assertNull(InviteTokenParser.extractToken("short"))
        assertNull(InviteTokenParser.extractToken("https://example.com/other/path"))
        assertNull(InviteTokenParser.extractToken("hello world!"))
    }
}
