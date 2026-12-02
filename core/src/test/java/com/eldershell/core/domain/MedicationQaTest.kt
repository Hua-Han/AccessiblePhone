package com.eldershell.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「我什么时候吃药」这类本地回答的单测。 */
class MedicationQaTest {

    private val meds = listOf(
        Medication(
            id = 1, name = "降压药", dose = "一片",
            times = listOf(8 * 60, 18 * 60), note = null, enabled = true,
        ),
    )

    @Test
    fun `问什么时候吃药能答出药名和时间`() {
        val a = MedicationQa.answer("我什么时候吃药", meds)
        assertNotNull(a)
        assertTrue(a!!.contains("降压药"))
        assertTrue(a.contains("早上 8 点"))
        assertTrue(a.contains("晚上 6 点"))
    }

    @Test
    fun `问设了哪些提醒也能答`() {
        val a = MedicationQa.answer("我设了哪些吃药提醒", meds)
        assertNotNull(a)
        assertTrue(a!!.contains("降压药"))
    }

    @Test
    fun `没设过时明确说明还没设`() {
        val a = MedicationQa.answer("我几点吃药", emptyList())
        assertNotNull(a)
        assertTrue(a!!.contains("还没设"))
    }

    @Test
    fun `帮我设吃药提醒是动作请求，不能在这里被抢答`() {
        assertNull(MedicationQa.answer("帮我设吃药提醒", meds))
        assertNull(MedicationQa.answer("我想设一个吃药的提醒", meds))
    }

    @Test
    fun `跟吃药无关的问题不接`() {
        assertNull(MedicationQa.answer("今天天气怎么样", meds))
        assertNull(MedicationQa.answer("给闺女打电话", meds))
    }

    @Test
    fun `停用的提醒不会被念出来`() {
        val list = listOf(
            meds[0],
            Medication(id = 2, name = "以前的药", dose = "两片", times = listOf(600), note = null, enabled = false),
        )
        val a = MedicationQa.answer("我几点吃药", list)
        assertNotNull(a)
        assertTrue(a!!.contains("降压药"))
        assertTrue("停用的药不该出现", !a.contains("以前的药"))
    }

    @Test
    fun `多个时间点都念出来`() {
        val a = MedicationQa.answer("我什么时候吃药", meds)!!
        assertTrue(a.contains("早上 8 点"))
        assertTrue(a.contains("晚上 6 点"))
    }

    @Test
    fun `返回的清单按药分组，一药一行`() {
        val two = meds + Medication(
            id = 3, name = "钙片", dose = "两片", times = listOf(12 * 60), note = null, enabled = true,
        )
        val a = MedicationQa.answer("我几点吃药", two)!!
        // 每种药一行，形如「降压药，一次一片，早上 8 点、晚上 6 点」
        val medLines = a.lines().filter { it.contains("，一次") }
        assertEquals(2, medLines.size)
        assertTrue(medLines.any { it.startsWith("降压药") })
        assertTrue(medLines.any { it.startsWith("钙片") })
    }
}
