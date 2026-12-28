package `in`.satishyadav.setulan

import `in`.satishyadav.setulan.util.SafStreamHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicLong

class StreamingChunkTest {

    /**
     * Generates deterministic synthetic bytes on-the-fly without holding the whole payload in RAM.
     */
    private class SyntheticInputStream(private val totalBytes: Long) : InputStream() {
        private var position = 0L

        override fun read(): Int {
            if (position >= totalBytes) return -1
            return (position++ and 0xFFL).toInt()
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (position >= totalBytes) return -1
            val toRead = minOf(len.toLong(), totalBytes - position).toInt()
            for (i in 0 until toRead) {
                b[off + i] = ((position + i) and 0xFFL).toByte()
            }
            position += toRead
            return toRead
        }
    }

    private class CountingOutputStream(
        private val onWriteSize: (Int) -> Unit = {}
    ) : OutputStream() {
        val totalWritten = AtomicLong(0L)
        var maxChunkSize = 0
            private set

        override fun write(b: Int) {
            totalWritten.incrementAndGet()
            if (1 > maxChunkSize) maxChunkSize = 1
            onWriteSize(1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            totalWritten.addAndGet(len.toLong())
            if (len > maxChunkSize) maxChunkSize = len
            onWriteSize(len)
        }
    }

    @Test
    fun streamsLargePayloadWithFixed64KbBufferWithoutFullBuffering() = runTest {
        val totalSize = 20L * 1024L * 1024L // 20 MB synthetic stream (zero 20 MB heap allocation)
        val input = SyntheticInputStream(totalSize)
        val output = CountingOutputStream()
        var chunkCallbacks = 0
        var chunkBytesSum = 0L

        SafStreamHelper.streamInputRange(
            input = input,
            output = output,
            startOffset = 0L,
            lengthToCopy = totalSize,
            onChunk = { bytesRead ->
                chunkCallbacks++
                chunkBytesSum += bytesRead
            }
        )

        assertEquals(64 * 1024, SafStreamHelper.STREAM_BUFFER_SIZE)
        assertEquals(totalSize, output.totalWritten.get())
        assertEquals(totalSize, chunkBytesSum)
        assertTrue(
            "Single chunk must never exceed 64 KB buffer; got ${output.maxChunkSize}",
            output.maxChunkSize <= SafStreamHelper.STREAM_BUFFER_SIZE
        )
        assertTrue("Expected multiple streaming chunk callbacks", chunkCallbacks >= 320)
    }

    @Test
    fun supportsPartialHttpRangeStreaming() = runTest {
        val totalSize = 512L * 1024L
        val range = requireNotNull(SafStreamHelper.parseByteRange("bytes=1024-4095", totalSize))
        assertEquals(1024L, range.start)
        assertEquals(4095L, range.endInclusive)
        assertEquals(3072L, range.contentLength)

        val output = CountingOutputStream()
        SafStreamHelper.streamInputRange(
            input = SyntheticInputStream(totalSize),
            output = output,
            startOffset = range.start,
            lengthToCopy = range.contentLength,
            onChunk = {}
        )
        assertEquals(3072L, output.totalWritten.get())

        // Unsatisfiable range returns sentinel (-1, -1)
        val invalid = requireNotNull(SafStreamHelper.parseByteRange("bytes=9999999-", totalSize))
        assertEquals(-1L, invalid.start)

        // Missing/unsupported header returns null
        assertNull(SafStreamHelper.parseByteRange(null, totalSize))
    }

    @Test
    fun cancelsStreamingPromptlyWhenCoroutineIsCancelled() = runTest {
        val totalSize = 50L * 1024L * 1024L
        var chunksBeforeCancel = 0
        var caughtCancel = false

        val job = launch {
            try {
                SafStreamHelper.streamInputRange(
                    input = SyntheticInputStream(totalSize),
                    output = CountingOutputStream(),
                    startOffset = 0L,
                    lengthToCopy = totalSize,
                    onChunk = {
                        chunksBeforeCancel++
                        if (chunksBeforeCancel >= 3) {
                            cancel("Simulated user cancel")
                        }
                    }
                )
            } catch (_: CancellationException) {
                caughtCancel = true
            }
        }
        job.join()

        assertTrue("Streaming must stop on cancellation", caughtCancel)
        assertTrue("Should abort after only a few chunks, got $chunksBeforeCancel", chunksBeforeCancel in 3..5)
    }
}
