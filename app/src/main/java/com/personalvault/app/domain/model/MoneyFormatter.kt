package com.personalvault.app.domain.model

/**
 * Exact integer minor-unit currency parser and formatter.
 * Never uses Float or Double for monetary calculations.
 */
object MoneyFormatter {

    val SUPPORTED_CURRENCIES: List<String> = listOf("IDR", "USD", "SGD", "MYR", "EUR", "JPY")

    fun fractionDigits(currencyCode: String): Int = when (currencyCode.uppercase()) {
        "IDR", "JPY", "KRW" -> 0
        else -> 2
    }

    fun parseMinorUnits(rawInput: String, currencyCode: String): Long? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val decimals = fractionDigits(currencyCode)
        return runCatching {
            if (decimals == 0) {
                if (!trimmed.all { it.isDigit() }) return null
                val parsed = trimmed.toLong()
                if (parsed <= 0L) null else parsed
            } else {
                val normalized = trimmed.replace(',', '.')
                val parts = normalized.split('.')
                if (parts.size > 2) return null
                val wholePart = parts[0]
                if (wholePart.isEmpty() || !wholePart.all { it.isDigit() }) return null

                val fracPart = if (parts.size == 2) parts[1] else ""
                if (fracPart.length > decimals || !fracPart.all { it.isDigit() }) return null

                val paddedFrac = fracPart.padEnd(decimals, '0')
                val wholeMinor = Math.multiplyExact(wholePart.toLong(), 100L)
                val fracMinor = if (paddedFrac.isEmpty()) 0L else paddedFrac.toLong()
                val total = Math.addExact(wholeMinor, fracMinor)
                if (total <= 0L) null else total
            }
        }.getOrNull()
    }

    fun formatMinorUnits(amountMinor: Long, currencyCode: String): String {
        val upperCode = currencyCode.uppercase()
        val decimals = fractionDigits(upperCode)
        val isNegative = amountMinor < 0L
        val absValue = if (amountMinor == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(amountMinor)
        val signPrefix = if (isNegative) "-" else ""

        return if (decimals == 0) {
            val grouped = groupThousands(absValue.toString(), '.')
            "$signPrefix$upperCode $grouped"
        } else {
            val whole = absValue / 100L
            val cents = (absValue % 100L).toString().padStart(2, '0')
            val grouped = groupThousands(whole.toString(), ',')
            "$signPrefix$upperCode $grouped.$cents"
        }
    }

    fun formatInputValue(amountMinor: Long, currencyCode: String): String {
        val decimals = fractionDigits(currencyCode)
        return if (decimals == 0) {
            amountMinor.toString()
        } else {
            val whole = amountMinor / 100L
            val cents = (amountMinor % 100L).toString().padStart(2, '0')
            "$whole.$cents"
        }
    }

    private fun groupThousands(digits: String, separator: Char): String {
        if (digits.length <= 3) return digits
        val sb = StringBuilder(digits.length + digits.length / 3)
        var count = 0
        for (i in digits.lastIndex downTo 0) {
            sb.append(digits[i])
            count++
            if (count == 3 && i != 0) {
                sb.append(separator)
                count = 0
            }
        }
        return sb.reverse().toString()
    }
}
