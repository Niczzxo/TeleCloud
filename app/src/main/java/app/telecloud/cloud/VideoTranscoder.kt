package app.telecloud.cloud

import android.media.*
import java.io.File
import java.nio.ByteBuffer

/** On-device smaller video copy: decode -> surface -> encode at lower height, audio copied. */
object VideoTranscoder {
    fun transcode(input: File, output: File, targetHeight: Int): Boolean {
        var extractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        try {
            extractor = MediaExtractor()
            extractor.setDataSource(input.absolutePath)
            var videoTrack = -1; var audioTrack = -1
            var videoFormat: MediaFormat? = null; var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && videoTrack < 0) {
                    videoTrack = i; videoFormat = format
                } else if (mime.startsWith("audio/") && audioTrack < 0) {
                    audioTrack = i; audioFormat = format
                }
            }
            if (videoTrack < 0 || videoFormat == null) return false
            val srcW = videoFormat.getInteger(MediaFormat.KEY_WIDTH)
            val srcH = videoFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val outH = minOf(targetHeight, srcH).let { if (it % 2 == 0) it else it - 1 }
            val outW = (srcW * outH / srcH).let { if (it % 2 == 0) it else it - 1 }
                .coerceAtLeast(16)
            val encodeFormat = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, outW * outH * 2)
                setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(encodeFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            val mime = videoFormat.getString(MediaFormat.KEY_MIME)!!
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(videoFormat, inputSurface, null, 0)
            decoder.start()
            extractor.selectTrack(videoTrack)

            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxVideo = -1; var muxAudio = -1
            var muxStarted = false
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false; var outputDone = false
            val timeout = 10_000L
            while (!outputDone) {
                if (!inputDone) {
                    val index = decoder.dequeueInputBuffer(timeout)
                    if (index >= 0) {
                        val buffer = decoder.getInputBuffer(index)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(index, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(index, 0, size,
                                extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                var decoderIndex = decoder.dequeueOutputBuffer(bufferInfo, timeout)
                while (decoderIndex >= 0) {
                    val render = bufferInfo.size > 0
                    decoder.releaseOutputBuffer(decoderIndex, render)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        encoder.signalEndOfInputStream()
                    }
                    decoderIndex = decoder.dequeueOutputBuffer(bufferInfo, 0)
                }
                var encoderIndex = encoder.dequeueOutputBuffer(bufferInfo, timeout)
                while (encoderIndex >= 0 || encoderIndex ==
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (encoderIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (muxStarted) return false
                        muxVideo = muxer.addTrack(encoder.outputFormat)
                        if (audioFormat != null) muxAudio = muxer.addTrack(audioFormat)
                        muxer.start(); muxStarted = true
                    } else {
                        val encoded = encoder.getOutputBuffer(encoderIndex)!!
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                            bufferInfo.size = 0
                        }
                        if (bufferInfo.size > 0 && muxStarted) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(muxVideo, encoded, bufferInfo)
                        }
                        val eos = bufferInfo.flags and
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        encoder.releaseOutputBuffer(encoderIndex, false)
                        if (eos) outputDone = true
                    }
                    encoderIndex = encoder.dequeueOutputBuffer(bufferInfo, 0)
                }
            }
            if (audioTrack >= 0 && muxStarted && muxAudio >= 0) {
                val audioExtractor = MediaExtractor()
                audioExtractor.setDataSource(input.absolutePath)
                audioExtractor.selectTrack(audioTrack)
                val buffer = ByteBuffer.allocate(1024 * 1024)
                val info = MediaCodec.BufferInfo()
                while (true) {
                    val size = audioExtractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    info.offset = 0; info.size = size
                    info.presentationTimeUs = audioExtractor.sampleTime
                    info.flags = audioExtractor.sampleFlags
                    muxer.writeSampleData(muxAudio, buffer, info)
                    audioExtractor.advance()
                }
                audioExtractor.release()
            }
            return muxStarted && output.exists() && output.length() > 0
        } catch (e: Exception) {
            TcLog.w("video_transcode", e)
            return false
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { inputSurface?.release() } catch (_: Exception) {}
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor?.release() } catch (_: Exception) {}
        }
    }
}
