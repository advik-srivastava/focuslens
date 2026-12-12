package com.crazifiedstudios.focuslens

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crazifiedstudios.focuslens.data.Prefs
import com.crazifiedstudios.focuslens.system.Pin
import com.crazifiedstudios.focuslens.system.Pin.Result
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class PinTest {
    private val prefs = Prefs(ApplicationProvider.getApplicationContext<Context>())
    private var up = 1_000_000L
    private var boot = 1

    // The real key lives in Android's Keystore, which doesn't exist on a computer.
    private val pin = Pin(prefs, { it.reversedArray() }, { up }, { boot })

    @Before fun setUp() = runBlocking { pin.set("4821") }

    @Test fun rightAndWrong() = runBlocking {
        assertTrue(pin.exists())
        assertEquals(Result.Wrong, pin.check("0000"))
        assertEquals(Result.Right, pin.check("4821"))
    }

    @Test fun neitherPinNorCodeIsStored() = runBlocking {
        val code = pin.newCode()
        listOf("pin", "recovery").forEach { key ->
            val saved = prefs.text(key)!!
            assertFalse(saved.contains("4821") || saved.contains(code))
        }
    }

    @Test fun fiveWrongTriesMeanAWait() = runBlocking {
        repeat(4) { assertEquals(Result.Wrong, pin.check("0000")) }
        assertEquals(Result.Wait(Pin.WAIT), pin.check("0000"))
        assertTrue("The right PIN has to wait too", pin.check("4821") is Result.Wait)
        up += Pin.WAIT - 1
        assertTrue(pin.check("4821") is Result.Wait)
        up += 1
        assertEquals(Result.Right, pin.check("4821"))
    }

    @Test fun restartingThePhoneDoesNotSkipTheWait() = runBlocking {
        repeat(5) { pin.check("0000") }
        boot = 2
        up = 5_000
        assertEquals(Result.Wait(Pin.WAIT), pin.check("4821"))
        up += Pin.WAIT
        assertEquals(Result.Right, pin.check("4821"))
    }

    @Test fun recoveryCodeSharesTheLimitAndCanBeReplaced() = runBlocking {
        val old = pin.newCode()
        assertEquals(Result.Right, pin.checkCode("${old.take(4)}-${old.drop(4)}"))
        val new = pin.newCode()
        if (new != old) assertEquals(Result.Wrong, pin.checkCode(old))
        repeat(4) { pin.checkCode("0000-000$it") }
        assertTrue(pin.check("4821") is Result.Wait)
    }
}
