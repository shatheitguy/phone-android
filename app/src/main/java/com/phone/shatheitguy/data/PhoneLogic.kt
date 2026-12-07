package com.phone.shatheitguy.data

import java.text.Normalizer
import java.util.Calendar
import java.util.TimeZone

// Pure logic with no Android dependencies, so it can be unit tested on the JVM.

/** Keypad letters, like the ones printed under each digit. */
object T9 {
    private val layout = mapOf(
        '2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL",
        '6' to "MNO", '7' to "PQRS", '8' to "TUV", '9' to "WXYZ",
    )
    private val toDigit: Map<Char, Char> = buildMap { for ((d, ls) in layout) for (l in ls) put(l, d) }

    fun lettersFor(digit: Char): String = layout[digit] ?: ""

    /** Removes accents so "José" types as 5673. */
    fun plain(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** The digit for a letter or digit; null for anything else. */
    fun digitOf(c: Char): Char? = when {
        c in '0'..'9' -> c
        else -> toDigit[c.uppercaseChar()]
    }

    /** "Anna Bell" → ["2662", "2355"] */
    fun words(name: String): List<String> =
        plain(name).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
            .map { w -> w.mapNotNull { digitOf(it) }.joinToString("") }.filter { it.isNotEmpty() }

    /**
     * How well typed [digits] match [name]: 3 = a whole word starts with it, 2 = it starts a later word
     * and runs on into the next words ("Anna Bell" with 26622), 1 = the initials ("AB" = 22), 0 = no match.
     */
    fun score(name: String, digits: String): Int {
        if (digits.isEmpty()) return 0
        val ws = words(name)
        if (ws.isEmpty()) return 0
        if (ws.first().startsWith(digits)) return 3
        for (i in ws.indices) {
            val run = ws.drop(i).joinToString("")
            if (run.startsWith(digits)) return if (i == 0) 3 else 2
        }
        if (ws.size > 1 && ws.joinToString("") { it.take(1) }.startsWith(digits)) return 1
        return 0
    }

    fun matches(name: String, digits: String) = score(name, digits) > 0
}

object Numbers {
    /** Digits plus a leading +, and the dial characters * # , ; — letters become their keypad digits. */
    fun normalize(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) {
            when {
                ch == '+' -> if (sb.isEmpty()) sb.append('+')
                ch in '0'..'9' || ch == '*' || ch == '#' || ch == ',' || ch == ';' -> sb.append(ch)
                // Fullwidth and Arabic-Indic digits typed on some keyboards.
                ch.isDigit() -> sb.append(Character.getNumericValue(ch).coerceIn(0, 9))
                ch.isLetter() -> T9.digitOf(ch)?.let { sb.append(it) }
            }
        }
        return sb.toString()
    }

    /** Only the digits (and a leading +), for comparing numbers. */
    fun digitsOnly(raw: String): String {
        val n = normalize(raw)
        val plus = n.startsWith("+")
        return (if (plus) "+" else "") + n.filter { it in '0'..'9' }
    }

    /**
     * Whether two numbers are the same phone, ignoring formatting, country code and a trunk 0:
     * "+971 50 123 4567", "0501234567" and "50-123-4567" all match.
     */
    fun same(a: String, b: String): Boolean {
        val x = digitsOnly(a).removePrefix("+")
        val y = digitsOnly(b).removePrefix("+")
        if (x.isEmpty() || y.isEmpty()) return false
        if (x == y) return true
        val n = minOf(x.length, y.length)
        // Short codes (e.g. 101, *123#) must match exactly.
        if (n < 7) return false
        val tail = minOf(n, 9)
        return x.takeLast(tail) == y.takeLast(tail)
    }

    /** A stable key for grouping calls from one number. */
    fun key(raw: String): String {
        val d = digitsOnly(raw).removePrefix("+")
        return if (d.length >= 7) d.takeLast(9) else d.ifEmpty { raw.trim() }
    }

    /** Whether the number has anything you could dial. */
    fun dialable(raw: String) = normalize(raw).any { it in '0'..'9' }

    /**
     * Simple grouping used when the phone can't format a number for the region: keeps a +country code
     * and splits the rest into readable blocks, e.g. "+971 50 123 4567" or "050 123 4567".
     */
    fun group(raw: String): String {
        val n = normalize(raw)
        if (n.any { it == '*' || it == '#' || it == ',' || it == ';' }) return n
        val plus = n.startsWith("+")
        val d = n.removePrefix("+")
        if (d.length < 5) return n
        val blocks = ArrayList<String>()
        var rest = d
        if (plus) {
            val cc = countryCodeLength(d)
            blocks += "+" + d.take(cc)
            rest = d.drop(cc)
        }
        // Last 7 digits as 3 + 4, whatever precedes them as one block.
        if (rest.length > 7) { blocks += rest.dropLast(7); rest = rest.takeLast(7) }
        if (rest.length > 4) { blocks += rest.dropLast(4); blocks += rest.takeLast(4) } else blocks += rest
        return blocks.joinToString(" ")
    }

    private val oneDigit = setOf("1", "7")
    private val twoDigit = setOf(
        "20", "27", "30", "31", "32", "33", "34", "36", "39", "40", "41", "43", "44", "45", "46", "47", "48", "49",
        "51", "52", "53", "54", "55", "56", "57", "58", "60", "61", "62", "63", "64", "65", "66", "81", "82", "84", "86",
        "90", "91", "92", "93", "94", "95", "98",
    )

    fun countryCodeLength(d: String): Int = when {
        d.take(1) in oneDigit -> 1
        d.take(2) in twoDigit -> 2
        else -> 3
    }.coerceAtMost(d.length)
}

/** A call in the log, without Android types. */
data class CallEntry(
    val id: Long,
    val number: String,
    val name: String?,
    val type: Int,
    val date: Long,
    val duration: Long,
    val account: String? = null,
    val label: String? = null,
    val photo: String? = null,
) {
    val missed get() = type == TYPE_MISSED || type == TYPE_REJECTED_MISSED
    val outgoing get() = type == TYPE_OUTGOING
    val blocked get() = type == TYPE_BLOCKED
    val rejected get() = type == TYPE_REJECTED

    companion object {
        // Same values as android.provider.CallLog.Calls.
        const val TYPE_INCOMING = 1
        const val TYPE_OUTGOING = 2
        const val TYPE_MISSED = 3
        const val TYPE_VOICEMAIL = 4
        const val TYPE_REJECTED = 5
        const val TYPE_BLOCKED = 6
        const val TYPE_ANSWERED_EXTERNALLY = 7
        private const val TYPE_REJECTED_MISSED = -1
    }
}

/** One row in Recents: back-to-back calls with the same number, of the same kind, on the same day. */
data class RecentGroup(val calls: List<CallEntry>) {
    val first get() = calls.first()
    val count get() = calls.size
    val missed get() = first.missed
}

object Recents {
    /** Calls must already be newest first. */
    fun group(calls: List<CallEntry>, zone: TimeZone = TimeZone.getDefault()): List<RecentGroup> {
        val out = ArrayList<RecentGroup>()
        var cur = ArrayList<CallEntry>()
        val cal = Calendar.getInstance(zone)
        fun day(ms: Long): Int { cal.timeInMillis = ms; return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR) }
        for (c in calls) {
            val prev = cur.lastOrNull()
            val joins = prev != null &&
                Numbers.key(prev.number) == Numbers.key(c.number) &&
                prev.missed == c.missed &&
                (prev.outgoing == c.outgoing || (!prev.missed && !c.missed)) &&
                day(prev.date) == day(c.date)
            if (joins) cur.add(c) else {
                if (cur.isNotEmpty()) out += RecentGroup(cur)
                cur = arrayListOf(c)
            }
        }
        if (cur.isNotEmpty()) out += RecentGroup(cur)
        return out
    }

    /** "1:05:09", "12:31" or "45 seconds" style, as in the call details. */
    fun duration(seconds: Long): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> "$h hour${if (h == 1L) "" else "s"}, $m minute${if (m == 1L) "" else "s"}"
            m > 0 -> "$m minute${if (m == 1L) "" else "s"}"
            else -> "$s second${if (s == 1L) "" else "s"}"
        }
    }

    /** The in-call timer: "0:07", "12:31", "1:05:09". */
    fun timer(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

object Names {
    /** The A–Z index letter for a name; "#" for numbers and symbols. */
    fun section(name: String): String {
        val c = T9.plain(name.trim()).firstOrNull()?.uppercaseChar() ?: return "#"
        return if (c in 'A'..'Z') c.toString() else if (c.isLetter()) c.toString() else "#"
    }

    /** One or two initials for the avatar. */
    fun initials(name: String): String {
        val ws = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() && it.first().isLetter() }
        return when {
            ws.isEmpty() -> ""
            ws.size == 1 -> ws[0].take(1).uppercase()
            else -> (ws.first().take(1) + ws.last().take(1)).uppercase()
        }
    }

    /** Sorts like the iPhone: letters A–Z first, then everything else under "#". */
    val order: Comparator<String> = Comparator { a, b ->
        val sa = section(a) == "#"
        val sb = section(b) == "#"
        if (sa != sb) (if (sa) 1 else -1) else T9.plain(a).compareTo(T9.plain(b), ignoreCase = true)
    }
}
