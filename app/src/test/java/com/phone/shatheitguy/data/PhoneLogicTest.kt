package com.phone.shatheitguy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class T9Test {
    @Test fun wordsBecomeDigits() {
        assertEquals(listOf("2662", "2355"), T9.words("Anna Bell"))
        assertEquals(listOf("5673"), T9.words("José"))
    }

    @Test fun firstNameMatchesBest() {
        assertEquals(3, T9.score("Anna Bell", "266"))
        assertEquals(3, T9.score("Anna Bell", "2662"))
    }

    @Test fun laterWordsAndRunOnMatch() {
        assertEquals(2, T9.score("Anna Bell", "2355"))
        assertEquals(3, T9.score("Anna Bell", "26622"))
        assertEquals(2, T9.score("Mary Ann Lee", "266533"))
    }

    @Test fun initialsMatch() {
        assertEquals(1, T9.score("Anna Bell", "22"))
    }

    @Test fun noMatch() {
        assertEquals(0, T9.score("Anna Bell", "9"))
        assertEquals(0, T9.score("Anna Bell", ""))
        assertFalse(T9.matches("", "2"))
    }

    @Test fun lettersUnderKeys() {
        assertEquals("PQRS", T9.lettersFor('7'))
        assertEquals("", T9.lettersFor('1'))
    }
}

class NumbersTest {
    @Test fun normalizeStripsFormatting() {
        assertEquals("+971501234567", Numbers.normalize("+971 (50) 123-4567"))
        assertEquals("0501234567", Numbers.normalize(" 050 123 4567 "))
        assertEquals("*123#", Numbers.normalize("*123#"))
        assertEquals("18003569377", Numbers.normalize("1-800-FLOWERS"))
    }

    @Test fun plusOnlyAtStart() {
        assertEquals("+4412", Numbers.normalize("+44+12"))
        assertEquals("12", Numbers.normalize("1+2"))
    }

    @Test fun arabicIndicDigits() {
        assertEquals("0501", Numbers.normalize("٠٥٠١"))
    }

    @Test fun sameNumberAcrossFormats() {
        assertTrue(Numbers.same("+971 50 123 4567", "0501234567"))
        assertTrue(Numbers.same("+1 (415) 555-0100", "415-555-0100"))
        assertFalse(Numbers.same("0501234567", "0501234568"))
    }

    @Test fun shortCodesMustMatchExactly() {
        assertTrue(Numbers.same("999", "999"))
        assertFalse(Numbers.same("101", "9101"))
        assertFalse(Numbers.same("", ""))
    }

    @Test fun groupingFallback() {
        assertEquals("+971 50 123 4567", Numbers.group("+971501234567"))
        assertEquals("+44 207 946 0000", Numbers.group("+442079460000"))
        assertEquals("050 123 4567", Numbers.group("0501234567"))
        assertEquals("1234", Numbers.group("1234"))
        assertEquals("*100#", Numbers.group("*100#"))
    }

    @Test fun keyIgnoresCountryCode() {
        assertEquals(Numbers.key("+971501234567"), Numbers.key("0501234567"))
    }

    @Test fun dialable() {
        assertTrue(Numbers.dialable("+1"))
        assertFalse(Numbers.dialable("+"))
    }
}

class RecentsTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 86_400_000L
    private val t0 = 20_000 * day + 12 * 3_600_000L

    private fun call(id: Long, number: String, type: Int, at: Long) = CallEntry(id, number, null, type, at, 60)

    @Test fun backToBackCallsFromOneNumberGroup() {
        val calls = listOf(
            call(1, "+971501234567", CallEntry.TYPE_MISSED, t0),
            call(2, "0501234567", CallEntry.TYPE_MISSED, t0 - 60_000),
            call(3, "050 123 4567", CallEntry.TYPE_MISSED, t0 - 120_000),
        )
        val g = Recents.group(calls, utc)
        assertEquals(1, g.size)
        assertEquals(3, g[0].count)
        assertTrue(g[0].missed)
    }

    @Test fun missedAndAnsweredStaySeparate() {
        val calls = listOf(
            call(1, "0501234567", CallEntry.TYPE_MISSED, t0),
            call(2, "0501234567", CallEntry.TYPE_INCOMING, t0 - 60_000),
        )
        assertEquals(2, Recents.group(calls, utc).size)
    }

    @Test fun answeredCallsInAndOutGroupTogether() {
        val calls = listOf(
            call(1, "0501234567", CallEntry.TYPE_OUTGOING, t0),
            call(2, "0501234567", CallEntry.TYPE_INCOMING, t0 - 60_000),
        )
        assertEquals(1, Recents.group(calls, utc).size)
    }

    @Test fun differentDaysSplit() {
        val calls = listOf(
            call(1, "0501234567", CallEntry.TYPE_OUTGOING, t0),
            call(2, "0501234567", CallEntry.TYPE_OUTGOING, t0 - day),
        )
        assertEquals(2, Recents.group(calls, utc).size)
    }

    @Test fun otherNumberBreaksGroup() {
        val calls = listOf(
            call(1, "0501234567", CallEntry.TYPE_OUTGOING, t0),
            call(2, "0559999999", CallEntry.TYPE_OUTGOING, t0 - 1000),
            call(3, "0501234567", CallEntry.TYPE_OUTGOING, t0 - 2000),
        )
        assertEquals(3, Recents.group(calls, utc).size)
    }

    @Test fun emptyLog() {
        assertTrue(Recents.group(emptyList(), utc).isEmpty())
    }

    @Test fun timers() {
        assertEquals("0:07", Recents.timer(7))
        assertEquals("12:31", Recents.timer(751))
        assertEquals("1:05:09", Recents.timer(3909))
        assertEquals("45 seconds", Recents.duration(45))
        assertEquals("1 minute", Recents.duration(61))
        assertEquals("2 hours, 5 minutes", Recents.duration(7500))
        assertEquals("", Recents.duration(0))
    }
}

class NamesTest {
    @Test fun sections() {
        assertEquals("A", Names.section("anna"))
        assertEquals("E", Names.section("Élodie"))
        assertEquals("#", Names.section("+971 50"))
        assertEquals("#", Names.section(""))
    }

    @Test fun initials() {
        assertEquals("AB", Names.initials("Anna Maria Bell"))
        assertEquals("A", Names.initials("anna"))
        assertEquals("", Names.initials("+971"))
    }

    @Test fun lettersBeforeSymbols() {
        val sorted = listOf("+123", "bob", "Álvaro", "Carl").sortedWith(Names.order)
        assertEquals(listOf("Álvaro", "bob", "Carl", "+123"), sorted)
    }
}
