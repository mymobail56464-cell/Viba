package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class VoiceRecorderManager(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var startMillis: Long = 0L
    private var player: MediaPlayer? = null

    fun startRecording(lowDataMode: Boolean): Result<File> = try {
        stopRecording()
        val outFile = File(context.cacheDir, "biva_voice_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(if (lowDataMode) 16000 else 32000)
            setAudioEncodingBitRate(if (lowDataMode) 24000 else 48000)
            setOutputFile(outFile.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        activeFile = outFile
        startMillis = System.currentTimeMillis()
        Result.success(outFile)
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun stopRecording(): Pair<File?, Long> {
        val elapsedSec = ((System.currentTimeMillis() - startMillis) / 1000L).coerceAtLeast(1L)
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        val file = activeFile
        activeFile = null
        return file to elapsedSec
    }

    fun playUrl(url: String, onFinished: () -> Unit, onError: (String) -> Unit) {
        stopPlayback()
        try {
            player = MediaPlayer().apply {
                setDataSource(url)
                setOnPreparedListener { it.start() }
                setOnCompletionListener {
                    stopPlayback()
                    onFinished()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    onError("Unable to play voice message")
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Audio playback error")
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }
}
