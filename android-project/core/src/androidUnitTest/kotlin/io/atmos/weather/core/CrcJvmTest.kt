package io.atmos.weather.core

import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals

class CrcJvmTest {
    @Test fun sameAsJavaForEveryKindOfText() {
        listOf("晴朗", "比昨天高 {0}°", "Hello", "🌧️ 下雨", "繁體中文（香港）", "a\tb\nc").forEach { s ->
            assertEquals(CRC32().apply { update(s.toByteArray(Charsets.UTF_8)) }.value, Crc32.of(s), s)
        }
    }
}
