package com.example.data

import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

object PersianFormatters {

    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else if (ch == ',') {
                sb.append('٬')
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toPersianDigits(value: Int): String = toPersianDigits(value.toString())

    fun toPersianDigits(value: Long): String = toPersianDigits(value.toString())

    fun normalizeDigitsToAscii(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
                in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Normalizes Persian/Arabic letters (ي/ى -> ی, ك -> ک), digits, half-space (ZWNJ),
     * commas, and dashes so searches like "۵ ریال" or "پیشه وری" always match accurately.
     */
    fun normalizeForSearch(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
                in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
                'ي', 'ى' -> sb.append('ی')
                'ك' -> sb.append('ک')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'إ', 'أ', 'آ' -> sb.append('ا')
                '\u200C', '-', '–', '—', '،', ',', '٬', '/', '(', ')', '•' -> sb.append(' ')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    fun formatToman(amount: Long): String {
        val nf = NumberFormat.getNumberInstance(Locale.US)
        val formatted = nf.format(amount)
        return "${toPersianDigits(formatted)} تومان"
    }

    fun formatNumber(amount: Long): String {
        val nf = NumberFormat.getNumberInstance(Locale.US)
        return toPersianDigits(nf.format(amount))
    }

    fun formatCompactToman(amount: Long): String {
        val absVal = abs(amount)
        return when {
            absVal >= 1_000_000_000L -> {
                val billions = amount / 1_000_000_000.0
                toPersianDigits(String.format(Locale.US, "%.1f", billions)) + " م‌ت"
            }
            absVal >= 1_000_000L -> {
                val millions = amount / 1_000_000.0
                val str = if (millions % 1.0 == 0.0) {
                    millions.toLong().toString()
                } else {
                    String.format(Locale.US, "%.1f", millions)
                }
                toPersianDigits(str) + " م"
            }
            absVal >= 1_000L -> toPersianDigits("${amount / 1_000L} ه")
            else -> toPersianDigits(amount)
        }
    }

    fun ownershipLabel(count: Int): String =
        if (count <= 0) "در مجموعه نیست" else "${toPersianDigits(count)} عدد از این مدل"

    fun priceChangePercent(history: List<PricePoint>): Double? {
        if (history.size < 2) return null
        val first = history.first().priceToman.toDouble()
        val last = history.last().priceToman.toDouble()
        if (first <= 0.0) return null
        return ((last - first) / first) * 100.0
    }

    fun nowJalaliDateTime(): String {
        val cal = Calendar.getInstance()
        val gy = cal.get(Calendar.YEAR)
        val gm = cal.get(Calendar.MONTH) + 1
        val gd = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val (jy, jm, jd) = gregorianToJalali(gy, gm, gd)
        return String.format(
            Locale.US,
            "%04d/%02d/%02d %02d:%02d",
            jy, jm, jd, hour, minute
        )
    }

    fun nowJalaliDateOnly(): String {
        val cal = Calendar.getInstance()
        val (jy, jm, jd) = gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
        return String.format(Locale.US, "%04d/%02d/%02d", jy, jm, jd)
    }

    private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) +
            ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm = if (days < 186) 1 + (days / 31) else 7 + ((days - 186) / 30)
        val jd = 1 + if (days < 186) (days % 31) else ((days - 186) % 30)
        return Triple(jy, jm, jd)
    }

    fun escapeCsv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
