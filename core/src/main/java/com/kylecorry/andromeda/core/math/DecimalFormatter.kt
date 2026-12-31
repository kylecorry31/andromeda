package com.kylecorry.andromeda.core.math

import com.kylecorry.sol.math.MathExtensions.roundPlaces
import java.text.DecimalFormat
import java.util.concurrent.ConcurrentHashMap

object DecimalFormatter {

    private val formatterMap = ConcurrentHashMap<Int, DecimalFormat>()
    private val strictFormatterMap = ConcurrentHashMap<Int, DecimalFormat>()

    /**
     * Converts a number to a string without scientific notation or localization, for use in file formats and URIs
     */
    fun toPlainString(number: Double): String {
        return if (number.isFinite()) {
            number.toBigDecimal().toPlainString()
        } else {
            number.toString()
        }
    }

    /**
     * Like [toPlainString] for doubles, with only as many digits as a float holds
     */
    fun toPlainString(number: Float): String {
        return if (number.isFinite()) {
            number.toString().toBigDecimal().toPlainString()
        } else {
            number.toString()
        }
    }

    fun format(number: Number, decimalPlaces: Int, strict: Boolean = true): String {
        if (number.toDouble().isNaN() || number.toDouble().isInfinite()){
            return "-"
        }
        val n = number.toDouble().roundPlaces(decimalPlaces)
        val cache = if (strict) strictFormatterMap else formatterMap
        val existing = cache[decimalPlaces]
        if (existing != null){
            return existing.format(n)
        }
        if (decimalPlaces <= 0){
            val formatter = DecimalFormat("#")
            cache.putIfAbsent(0, formatter)
            return formatter.format(n)
        }

        val builder = StringBuilder(if (strict) "0." else "#.")
        for (i in 0 until decimalPlaces){
            builder.append(if (strict) '0' else '#')
        }

        val fmt = DecimalFormat(builder.toString())
        cache.putIfAbsent(decimalPlaces, fmt)
        return fmt.format(n)
    }
}