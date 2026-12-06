package com.tan.tocdonhac

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Đọc file nhạc và tính "sóng nhạc": mỗi 100 ms lấy 1 giá trị độ lớn (0..255).
 * Kết quả được lưu đệm để lần sau mở ngay.
 */
object Waveform {
    const val STEP_MS = 100L

    private fun cacheFile(ctx: Context, key: String): File {
        val dir = File(ctx.cacheDir, "wave")
        dir.mkdirs()
        val name = Integer.toHexString(key.hashCode()) + "_" + key.length + ".bin"
        return File(dir, name)
    }

    /**
     * Chạy ở luồng nền. [onProgress] được gọi định kỳ với bản sao dữ liệu đã tính được.
     * Trả về null nếu không đọc được hoặc bị hủy.
     */
    fun load(
        ctx: Context,
        uri: Uri,
        isCancelled: () -> Boolean,
        onProgress: (ByteArray) -> Unit
    ): ByteArray? {
        val key = uri.toString()
        val cache = cacheFile(ctx, key)
        if (cache.exists() && cache.length() > 0) {
            return try { cache.readBytes() } catch (e: Exception) { null }
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(ctx, uri, null)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    track = i; format = f; break
                }
            }
            if (track < 0 || format == null) return null
            extractor.selectTrack(track)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val durUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            val n = if (durUs > 0) (durUs / 1000 / STEP_MS).toInt() + 2 else 6 * 3600 * 10
            val out = ByteArray(n)

            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2

            val c = MediaCodec.createDecoderByType(mime)
            codec = c
            c.configure(format, null, null, 0)
            c.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastReport = SystemClock.elapsedRealtime()

            while (!outputDone) {
                if (isCancelled()) return null

                if (!inputDone) {
                    val ii = c.dequeueInputBuffer(10_000)
                    if (ii >= 0) {
                        val buf = c.getInputBuffer(ii)
                        val size = if (buf != null) extractor.readSampleData(buf, 0) else -1
                        if (size < 0) {
                            c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(ii, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val oi = c.dequeueOutputBuffer(info, 10_000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = c.outputFormat
                    if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (oi >= 0) {
                    if (info.size > 0 && sampleRate > 0 && channels > 0) {
                        val ob = c.getOutputBuffer(oi)
                        if (ob != null) {
                            ob.position(info.offset)
                            ob.limit(info.offset + info.size)
                            val sb = ob.order(ByteOrder.nativeOrder()).asShortBuffer()
                            val frames = sb.remaining() / channels
                            val baseMs = info.presentationTimeUs / 1000
                            var f = 0
                            while (f < frames) {
                                val v = abs(sb.get(f * channels).toInt())
                                val tMs = baseMs + f * 1000L / sampleRate
                                val b = (tMs / STEP_MS).toInt()
                                if (b in 0 until n) {
                                    val nv = min(255, v shr 7)
                                    if (nv > (out[b].toInt() and 0xFF)) out[b] = nv.toByte()
                                }
                                f += 16
                            }
                        }
                    }
                    c.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true

                    val now = SystemClock.elapsedRealtime()
                    if (now - lastReport > 600) {
                        lastReport = now
                        onProgress(out.copyOf())
                    }
                }
            }

            try { cache.writeBytes(out) } catch (_: Exception) { }
            return out
        } catch (e: Exception) {
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            try { codec?.release() } catch (_: Exception) { }
            try { extractor.release() } catch (_: Exception) { }
        }
    }

    fun clearCache(ctx: Context) {
        File(ctx.cacheDir, "wave").listFiles()?.forEach { it.delete() }
    }

    @Suppress("unused")
    private fun clamp(v: Int) = max(0, min(255, v))
}
