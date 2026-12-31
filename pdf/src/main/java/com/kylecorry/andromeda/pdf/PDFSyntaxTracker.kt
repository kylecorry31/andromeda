package com.kylecorry.andromeda.pdf

/** Follows the text of a PDF object one character at a time, to tell keywords apart from other text */
internal class PDFSyntaxTracker {

    private var depth = 0
    private var isEscaped = false
    private var isInComment = false
    private var isInName = false

    val isInString: Boolean
        get() = depth > 0

    /** True if the last character read is not part of a string, comment or name */
    val isCode: Boolean
        get() = !isInString && !isInComment && !isInName

    fun read(char: Char) {
        when {
            isEscaped -> isEscaped = false
            isInString -> readString(char)
            isInComment -> isInComment = char != '\n' && char != '\r'
            char == '(' -> {
                depth = 1
                isInName = false
            }

            char == '%' -> {
                isInComment = true
                isInName = false
            }

            char == '/' -> isInName = true
            char in NAME_ENDS -> isInName = false
        }
    }

    private fun readString(char: Char) {
        when (char) {
            '\\' -> isEscaped = true
            '(' -> depth++
            ')' -> depth--
        }
    }

    private companion object {
        const val NAME_ENDS = "\u0000\t\n\u000C\r )<>[]"
    }
}
