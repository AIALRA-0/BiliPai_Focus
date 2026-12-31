package com.android.purebilibili.data.model.response

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatReplyKnownSerializationTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun jsonWithExplicitZeroReply_preservesGenuineZero() {
        val stat = json.decodeFromString<Stat>("""{"view":120,"danmaku":3,"reply":0,"like":5}""")
        assertEquals(0, stat.reply)
        assertTrue(stat.replyKnown)
        assertEquals(0, stat.knownReplyCount)
    }

    @Test
    fun jsonOmittingReplyOrNullReply_marksCountUnknown() {
        val omitted = json.decodeFromString<Stat>("""{"view":120,"danmaku":3}""")
        assertEquals(0, omitted.reply)
        assertFalse(omitted.replyKnown)
        assertNull(omitted.knownReplyCount)

        val nullReply = json.decodeFromString<Stat>("""{"view":120,"reply":null}""")
        assertEquals(0, nullReply.reply)
        assertFalse(nullReply.replyKnown)
        assertNull(nullReply.knownReplyCount)
    }

    @Test
    fun cachedCountsKeepUnknownDistinctFromExplicitZero() {
        for (source in listOf("""{}""", """{"reply":null}""", """{"reply":0}""", """{"reply":17}""")) {
            val stat = json.decodeFromString<Stat>(source)
            assertEquals(stat, json.decodeFromString<Stat>(json.encodeToString(Stat.serializer(), stat)))
        }
    }

    @Test
    fun defaultConstructorIsUnknownWhilePositiveManualReplyIsKnown() {
        assertNull(Stat().knownReplyCount)
        assertNull(Stat(view = 50, danmaku = 2).knownReplyCount)
        assertEquals(9, Stat(view = 50, reply = 9).knownReplyCount)
        assertEquals(0, Stat(view = 50, reply = 0, replyKnown = true).knownReplyCount)
    }
}
