package com.fitora.tracking.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.fitora.tracking.coaching.SuppressionReason
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Speaks coaching lines from the foreground service (works with the screen locked and JS
 * suspended — ADR-007). Requests transient, duck-able audio focus per utterance so music
 * lowers rather than stops; if focus is denied (e.g. a phone call) the line is skipped, never
 * queued for later, because a late announcement is wrong information.
 */
class VoiceAnnouncer(context: Context) {
  sealed interface Result {
    data object Spoken : Result
    data class Skipped(val reason: String) : Result
  }

  private val appContext = context.applicationContext
  private val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val attributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()
  private val ids = AtomicInteger()
  @Volatile private var ready = false
  @Volatile private var failed = false
  private var focusRequest: AudioFocusRequest? = null
  private lateinit var tts: TextToSpeech

  init {
    tts = TextToSpeech(appContext) { status ->
      if (status == TextToSpeech.SUCCESS) {
        val lang = tts.setLanguage(Locale.getDefault()).let {
          if (it == TextToSpeech.LANG_MISSING_DATA || it == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.UK) else it
        }
        failed = lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED
        tts.setAudioAttributes(attributes)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) = Unit
          override fun onDone(utteranceId: String?) = abandonFocus()
          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) = abandonFocus()
          override fun onError(utteranceId: String?, errorCode: Int) = abandonFocus()
        })
        ready = !failed
      } else {
        failed = true
      }
      if (failed) Log.w(TAG, "TextToSpeech unavailable (status=$status)")
    }
  }

  fun speak(text: String): Result {
    if (text.isBlank()) return Result.Skipped(SuppressionReason.TTS_UNAVAILABLE)
    if (!ready) return Result.Skipped(SuppressionReason.TTS_UNAVAILABLE)
    if (!requestFocus()) return Result.Skipped(SuppressionReason.AUDIO_FOCUS_DENIED)
    val result = tts.speak(text, TextToSpeech.QUEUE_ADD, Bundle(), "fitora-${ids.incrementAndGet()}")
    if (result != TextToSpeech.SUCCESS) {
      abandonFocus()
      return Result.Skipped(SuppressionReason.TTS_UNAVAILABLE)
    }
    return Result.Spoken
  }

  fun shutdown() {
    runCatching { tts.stop() }
    runCatching { tts.shutdown() }
    abandonFocus()
    ready = false
  }

  private fun requestFocus(): Boolean {
    val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change ->
          if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            runCatching { tts.stop() }
          }
        }
        .build()
      focusRequest = req
      audio.requestAudioFocus(req)
    } else {
      @Suppress("DEPRECATION")
      audio.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
    }
    return granted == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
  }

  private fun abandonFocus() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      focusRequest?.let { audio.abandonAudioFocusRequest(it) }
      focusRequest = null
    } else {
      @Suppress("DEPRECATION")
      audio.abandonAudioFocus(null)
    }
  }

  private companion object {
    const val TAG = "FitoraVoice"
  }
}
