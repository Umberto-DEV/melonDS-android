package me.magnum.melonds.ui.emulator.render

import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FrameMessageAndroidTest {
    private val handler = Handler(Looper.getMainLooper())

    @Test
    fun keepsAllDeadlineBitsAndTargetWithoutAllocatingABundle() {
        for (deadline in arrayOf(null, 0L, 1L, -1L, 0x7fffffffL, 0x80000000L, 0xffffffffL,
            0x100000000L, 0x12345678fedcba98L, Long.MIN_VALUE, Long.MAX_VALUE)) {
            val message = handler.obtainFrameMessage(WHAT, deadline)
            try {
                assertSame(handler, message.target)
                assertEquals(WHAT, message.what)
                assertEquals(deadline ?: 0L, message.frameDeadlineNanos())
                assertNull("Unexpected Bundle for deadline $deadline", message.peekData())
            } finally {
                message.recycle()
            }
        }
    }

    // Keep the original Handler/Bundle path in the test as the in-process reference.
    private fun Handler.bundleMessage(what: Int, deadline: Long?): Message =
        obtainMessage(what).also { message ->
            message.data = Bundle().apply { putLong("frame-deadline", deadline ?: 0L) }
        }

    private fun Message.bundleDeadlineNanos(): Long = data.getLong("frame-deadline")

    @Test
    fun compareMessagePackingAndReadingOnArt() {
        // Pre-box both paths' inputs. Nothing is posted to the main looper.
        val inputs = Array<Long?>(BATCH) { i ->
            if (i % 5 == 0) null else 0x12345678fffffff0L + i
        }
        var expected = 0L
        repeat(BLOCKS) {
            for (deadline in inputs) expected = 31L * expected + (deadline ?: 0L)
        }
        repeat(20) {
            batch(false, inputs, 0L)
            batch(true, inputs, 0L)
        }
        for ((pair, order) in listOf("AA", "AB", "BA", "AB", "BA", "AB", "BA").withIndex()) {
            for ((position, path) in order.withIndex()) {
                val times = LongArray(BLOCKS)
                val candidate = path == 'B'
                var checksum = 0L
                val gcBefore = stat("art.gc.gc-count")
                val before = stat("art.gc.bytes-allocated")
                for (i in times.indices) {
                    val start = System.nanoTime()
                    checksum = batch(candidate, inputs, checksum)
                    times[i] = System.nanoTime() - start
                }
                val bytes = stat("art.gc.bytes-allocated") - before
                val collections = stat("art.gc.gc-count") - gcBefore
                assertEquals("Checksum in $order/$position", expected, checksum)
                times.sort()
                // Nearest ranks over 200 batches. Times here are batch averages.
                Log.i("FrameMessageBench", "pair=$pair order=$order index=$position path=$path " +
                    "blocks=$BLOCKS size=$BATCH bytes=$bytes gc=$collections checksum=$checksum " +
                    "nsPerOpP50=${times[99] / BATCH} p95=${times[189] / BATCH} " +
                    "p99=${times[197] / BATCH} max=${times.last() / BATCH}")
            }
        }
    }

    private fun batch(candidate: Boolean, inputs: Array<Long?>, seed: Long): Long {
        var checksum = seed
        for (deadline in inputs) {
            val message = if (candidate) handler.obtainFrameMessage(WHAT, deadline)
                else handler.bundleMessage(WHAT, deadline)
            try {
                val value = if (candidate) message.frameDeadlineNanos() else message.bundleDeadlineNanos()
                checksum = 31L * checksum + value
            } finally {
                message.recycle()
            }
        }
        return checksum
    }

    private fun stat(name: String): Long = checkNotNull(Debug.getRuntimeStat(name)?.toLongOrNull()) {
        "Missing ART runtime counter $name"
    }

    private companion object {
        const val WHAT = 73
        const val BATCH = 100
        const val BLOCKS = 200
    }
}
