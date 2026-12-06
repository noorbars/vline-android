package com.vpnclient.app.ui.components

object PersianDigits {
    private val PERSIAN_NUMBERS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun convert(input: String): String {
        val out = StringBuilder()
        for (c in input) {
            if (c in '0'..'9') {
                out.append(PERSIAN_NUMBERS[c - '0'])
            } else {
                out.append(c)
            }
        }
        return out.toString()
    }

    fun convert(number: Long): String = convert(number.toString())
    fun convert(number: Int): String = convert(number.toString())

    fun toJalaliDate(rawDate: String?): String {
        if (rawDate.isNullOrBlank()) return "—"
        val match = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""").find(rawDate) ?: return convert(rawDate)
        val gy = match.groupValues[1].toIntOrNull() ?: return convert(rawDate)
        val gm = match.groupValues[2].toIntOrNull() ?: return convert(rawDate)
        val gd = match.groupValues[3].toIntOrNull() ?: return convert(rawDate)

        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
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
        return convert(String.format("%04d/%02d/%02d", jy, jm, jd))
    }
}
