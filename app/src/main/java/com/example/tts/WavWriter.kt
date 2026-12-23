package com.example.tts

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Standard RIFF/WAVE PCM 16-bit mono writer for Pokka Mini 24 kHz audio output.
 */
class WavWriter(
    file: File,
    private val sampleRateHz: Int = 24_000,
    private val channels: Int = 1,
) : Closeable {

    private val raf = RandomAccessFile(file, "rw")
    private var dataBytesWritten = 0L

    init {
        raf.setLength(0)
        // Reserve 44-byte RIFF/WAVE header
        raf.write(ByteArray(44))
    }

    fun writeSamples(samples: ShortArray) {
        if (samples.isEmpty()) return
        val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            buf.putShort(s)
        }
        val bytes = buf.array()
        raf.write(bytes)
        dataBytesWritten += bytes.size
    }

    override fun close() {
        val byteRate = sampleRateHz * channels * 2
        val blockAlign = (channels * 2).toShort()
        val riffChunkSize = (36L + dataBytesWritten).toInt()

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(riffChunkSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // PCM format
        header.putShort(channels.toShort())
        header.putInt(sampleRateHz)
        header.putInt(byteRate)
        header.putShort(blockAlign)
        header.putShort(16) // bits per sample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataBytesWritten.toInt())

        raf.seek(0)
        raf.write(header.array())
        raf.close()
    }
}
