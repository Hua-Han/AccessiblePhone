package com.eldershell.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DomainModelTest {

    // ---- Contact ----

    @Test
    fun `联系人无照片时占位字符取姓名首字`() {
        val c = Contact(1, "张小敏", null, "13800000000", null, false, sortOrder = 0)
        assertEquals('张', c.placeholderChar)
    }

    @Test
    fun `联系人姓名为空时占位字符回退为问号`() {
        val c = Contact(1, "  ", null, null, null, false, sortOrder = 0)
        assertEquals('?', c.placeholderChar)
    }

    @Test
    fun `联系人英文姓名取首字母`() {
        val c = Contact(1, "Mike", null, null, null, false, sortOrder = 0)
        assertEquals('M', c.placeholderChar)
    }

    // ---- Medication ----

    @Test
    fun `药名或剂量为空应抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            Medication(1, " ", "1片", listOf(480), null, true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Medication(1, "降压药", "", listOf(480), null, true)
        }
    }

    @Test
    fun `没有服药时间应抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            Medication(1, "降压药", "1片", emptyList(), null, true)
        }
    }

    @Test
    fun `服药时间超出一天范围应抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            Medication(1, "降压药", "1片", listOf(1440), null, true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Medication(1, "降压药", "1片", listOf(-1), null, true)
        }
    }

    @Test
    fun `服药时间点按升序返回`() {
        val med = Medication(1, "降压药", "1片", listOf(900, 480, 1260), null, true)
        assertEquals(listOf(480, 900, 1260), med.sortedTimes)
    }

    @Test
    fun `时间标签格式化为HHmm`() {
        val med = Medication(1, "降压药", "1片", listOf(480), null, true)
        assertEquals("08:00", med.timeLabel(480))
        assertEquals("15:00", med.timeLabel(900))
        assertEquals("00:00", med.timeLabel(0))
        assertEquals("23:59", med.timeLabel(1439))
    }

    @Test
    fun `时间标签超出范围抛异常`() {
        val med = Medication(1, "降压药", "1片", listOf(480), null, true)
        assertThrows(IllegalArgumentException::class.java) { med.timeLabel(1440) }
    }

    // ---- FontScale ----

    @Test
    fun `默认字号档为大`() {
        assertEquals(FontScale.LARGE, FontScale.DEFAULT)
    }

    @Test
    fun `字号档位按值反查`() {
        assertEquals(FontScale.STANDARD, FontScale.fromValue(1.0f))
        assertEquals(FontScale.HUGE, FontScale.fromValue(1.45f))
        assertEquals(null, FontScale.fromValue(1.2f))
    }
}
