package com.eldershell.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactListTest {

    private fun c(id: Long, name: String, emergency: Boolean, order: Int) =
        Contact(id, name, null, null, null, emergency, sortOrder = order)

    @Test
    fun `紧急联系人永远排第一`() {
        val list = listOf(
            c(1, "张三", emergency = false, order = 0),
            c(2, "李四", emergency = true, order = 5),
            c(3, "王五", emergency = false, order = 1),
        )
        val sorted = ContactList.sorted(list)
        assertEquals("李四", sorted.first().name)
    }

    @Test
    fun `非紧急联系人按sortOrder升序`() {
        val list = listOf(
            c(1, "张三", false, 2),
            c(2, "李四", false, 0),
            c(3, "王五", false, 1),
        )
        val sorted = ContactList.sorted(list)
        assertEquals(listOf("李四", "王五", "张三"), sorted.map { it.name })
    }

    @Test
    fun `sortOrder相同按姓名排序`() {
        val list = listOf(
            c(1, "张三", false, 0),
            c(2, "李四", false, 0),
        )
        val sorted = ContactList.sorted(list)
        assertEquals(listOf("张三", "李四"), sorted.map { it.name })
    }

    @Test
    fun `紧急联系人获取`() {
        val list = listOf(c(1, "张三", false, 0), c(2, "李四", true, 0))
        assertEquals("李四", ContactList.emergency(list)!!.name)
    }

    @Test
    fun `无紧急联系人返回null`() {
        val list = listOf(c(1, "张三", false, 0))
        assertNull(ContactList.emergency(list))
    }
}

class MedicationSchedulerTest {

    private val sched = MedicationScheduler()

    private fun med(times: List<Int>, enabled: Boolean = true) =
        Medication(1, "降压药", "1片", times, null, enabled)

    @Test
    fun `到点且未吃返回最早到点时间`() {
        val m = med(listOf(480, 900)) // 8:00, 15:00
        assertEquals(480, sched.nextDue(m, nowMinuteOfDay = 500, takenMinutes = emptySet()))
    }

    @Test
    fun `已吃的到点时间不再提醒`() {
        val m = med(listOf(480, 900))
        assertEquals(900, sched.nextDue(m, nowMinuteOfDay = 1000, takenMinutes = setOf(480)))
    }

    @Test
    fun `时间未到不提醒`() {
        val m = med(listOf(900))
        assertNull(sched.nextDue(m, nowMinuteOfDay = 500, takenMinutes = emptySet()))
    }

    @Test
    fun `停用的药不提醒`() {
        val m = med(listOf(900), enabled = false)
        assertNull(sched.nextDue(m, nowMinuteOfDay = 1000, takenMinutes = emptySet()))
    }

    @Test
    fun `稍后10分钟重排`() {
        assertEquals(910, sched.snooze(900)) // 15:00 -> 15:10
    }

    @Test
    fun `稍后跨天回到当天`() {
        assertEquals(5, sched.snooze(1435)) // 23:55 + 10min -> 00:05
    }

    @Test
    fun `连续3次未确认停止打扰`() {
        assertFalse(sched.shouldStopReminding(2))
        assertTrue(sched.shouldStopReminding(3))
    }
}
