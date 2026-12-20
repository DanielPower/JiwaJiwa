package ca.danielpower.jstudy.audio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.Recording
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A line the server says isn't recorded is read by the phone straight away the next time, not after waiting out
 * StoryVoice.WAIT for a download that will never come (#2193: 食券を買うよ in The Ticket Machine waited 4 s each play).
 */
@RunWith(RobolectricTestRunner::class)
class ClipsTest {
    private val asked = AtomicInteger()
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())

    @Before
    fun start() {
        // The audio bucket answers 403 for a clip it doesn't have.
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                socket.use {
                    val input = it.getInputStream().bufferedReader()
                    while (!input.readLine().isNullOrEmpty()) Unit
                    asked.incrementAndGet()
                    it.getOutputStream().write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                }
            }
        }
    }

    @After
    fun stop() = server.close()

    @Test
    fun `a clip the server says isn't recorded is given up on at once the next time`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val clips = Clips(context, "http://127.0.0.1:${server.localPort}")
        val clip = Recording("audio/notrecorded.opus", 0f)

        assertNull(clips.await(clip, WAIT))
        assertEquals(1, asked.get())

        val start = System.nanoTime()
        assertNull(clips.await(clip, WAIT))
        val millis = (System.nanoTime() - start) / 1_000_000
        assertTrue("waited $millis ms for a clip known not to be recorded", millis < 500)
        assertEquals("asked the server again", 1, asked.get())
    }

    private companion object {
        const val WAIT = 3000L
    }
}
