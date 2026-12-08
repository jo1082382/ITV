package com.example.itv.presentation.components

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItvToastTest {

    private val registeredIds = mutableListOf<Long>()

    @After
    fun tearDown() {
        registeredIds.forEach { ItvToast.unregisterHost(it) }
        registeredIds.clear()
        ItvToast.dismiss()
    }

    private fun register(priority: Int = 0): Long {
        val id = ItvToast.registerHost(priority = priority)
        registeredIds += id
        return id
    }

    @Test
    fun `dialog host always outranks activity host regardless of registration order`() {
        val dialogId = register(priority = 1)
        val activityId = register(priority = 0)

        val topId = ItvToast.resolveTopHostId(ItvToast.activeHosts.value)
        assertEquals(dialogId, topId)
        assertTrue(dialogId != activityId)
    }

    @Test
    fun `later dialog host outranks earlier dialog host`() {
        val firstDialog = register(priority = 1)
        val secondDialog = register(priority = 1)

        assertEquals(secondDialog, ItvToast.resolveTopHostId(ItvToast.activeHosts.value))

        ItvToast.unregisterHost(secondDialog)
        registeredIds.remove(secondDialog)
        assertEquals(firstDialog, ItvToast.resolveTopHostId(ItvToast.activeHosts.value))
    }

    @Test
    fun `showInApp immediately replaces active toast and ignores blank messages`() {
        register(priority = 0)

        assertFalse(ItvToast.showInApp("   ", ItvToastTone.INFO))
        assertNull(ItvToast.currentToast.value)

        assertTrue(ItvToast.showInApp("스탬프 테두리를 적용했어요", ItvToastTone.SUCCESS))
        val first = ItvToast.currentToast.value
        assertNotNull(first)
        assertEquals("스탬프 테두리를 적용했어요", first!!.message)
        assertEquals(ItvToastTone.SUCCESS, first.tone)

        assertTrue(ItvToast.showInApp("포인트가 부족해요", ItvToastTone.WARNING, isLong = true))
        val second = ItvToast.currentToast.value
        assertNotNull(second)
        assertTrue(second!!.id > first.id)
        assertEquals("포인트가 부족해요", second.message)
        assertEquals(ItvToastTone.WARNING, second.tone)
        assertTrue(second.durationMs > first.durationMs)
    }

    @Test
    fun `dismiss with stale toast id does not clear newly replaced toast`() {
        register(priority = 0)

        ItvToast.showInApp("첫 번째 안내", ItvToastTone.INFO)
        val firstId = ItvToast.currentToast.value!!.id

        ItvToast.showInApp("두 번째 안내", ItvToastTone.SUCCESS)
        val secondId = ItvToast.currentToast.value!!.id

        ItvToast.dismiss(firstId)
        assertEquals(secondId, ItvToast.currentToast.value?.id)

        ItvToast.dismiss(secondId)
        assertNull(ItvToast.currentToast.value)
    }

    @Test
    fun `unregistering last host clears pending toast and disables in-app routing`() {
        val hostId = register(priority = 0)
        assertTrue(ItvToast.showInApp("저장했어요", ItvToastTone.SUCCESS))
        assertNotNull(ItvToast.currentToast.value)

        ItvToast.unregisterHost(hostId)
        registeredIds.remove(hostId)

        assertNull(ItvToast.currentToast.value)
        assertFalse(ItvToast.showInApp("백그라운드 안내", ItvToastTone.INFO))
    }

    @Test
    fun `computeToastBottomMarginPx falls back to safe nav bar clearance when insets are zero`() {
        assertEquals(
            144 + 264,
            computeToastBottomMarginPx(
                measuredSystemBottomPx = 0,
                fallbackSystemBottomPx = 144,
                bottomOffsetPx = 264
            )
        )
        assertEquals(
            72 + 354,
            computeToastBottomMarginPx(
                measuredSystemBottomPx = 72,
                fallbackSystemBottomPx = 144,
                bottomOffsetPx = 354
            )
        )
    }
}
