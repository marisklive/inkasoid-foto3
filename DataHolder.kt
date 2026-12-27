package com.example.inkasoidocr

object DataHolder {
    var radioNumber: String = ""
    var meterNumber: String = ""
    var meterIndication: String = ""
    var shouldFill: Boolean = false

    fun formatIndication(raw8Digits: String): String {
        val digitsOnly = raw8Digits.filter { it.isDigit() }
        if (digitsOnly.length != 8) return ""

        val wholePartRaw = digitsOnly.substring(0, 5)
        val litersPart = digitsOnly.substring(5, 8)
        val wholePart = wholePartRaw.trimStart('0').ifEmpty { "0" }

        return "$wholePart,$litersPart"
    }
}
