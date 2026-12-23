package com.kylecorry.andromeda.qr

import org.junit.Assert.assertEquals
import org.junit.Test

class QRTest {

    @Test
    fun encodesAllCharacters() {
        for (text in listOf("Trail Sense", "Caf\u00e9", "\u041f\u0440\u0438\u0432\u0435\u0442", "\u5c71 \ud83c\udfd4")) {
            assertEquals(text, QR.decode(QR.encode(text, 300, 300)))
        }
    }
}
