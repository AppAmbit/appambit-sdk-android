package com.appambitsdk.test.unit

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.appambit.sdk.utils.AppAmbitLogger
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test

class AppAmbitLoggerTest {

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0
        setEnabled(false)
    }

    @After
    fun tearDown() {
        setEnabled(false)
        unmockkAll()
    }

    @Test
    fun `release app prints nothing`() {
        AppAmbitLogger.init(contextWithFlags(0))

        AppAmbitLogger.d("Tag", "https://cms.appambit.com/api/v1/posts")
        AppAmbitLogger.e("Tag", "failed", RuntimeException())

        assertFalse(AppAmbitLogger.isEnabled())
        verify(exactly = 0) { Log.d(any(), any()) }
        verify(exactly = 0) { Log.e(any(), any(), any()) }
    }

    @Test
    fun `debuggable app prints to logcat`() {
        AppAmbitLogger.init(contextWithFlags(ApplicationInfo.FLAG_DEBUGGABLE))

        AppAmbitLogger.d("Tag", "hello")

        assertTrue(AppAmbitLogger.isEnabled())
        verify(exactly = 1) { Log.d("Tag", "hello") }
    }

    @Test
    fun `nothing is printed before init`() {
        AppAmbitLogger.d("Tag", "too early")

        verify(exactly = 0) { Log.d(any(), any()) }
    }

    @Test
    fun `a context that fails to answer counts as release`() {
        val context = mockk<Context>()
        every { context.applicationInfo } throws RuntimeException("Stub!")

        AppAmbitLogger.init(context)

        assertFalse(AppAmbitLogger.isEnabled())
    }

    private fun contextWithFlags(flags: Int): Context {
        val info = mockk<ApplicationInfo>(relaxed = true)
        info.flags = flags
        val context = mockk<Context>()
        every { context.applicationInfo } returns info
        return context
    }

    private fun setEnabled(value: Boolean) {
        val field = AppAmbitLogger::class.java.getDeclaredField("enabled")
        field.isAccessible = true
        field.set(null, value)
    }
}
