package com.example.util

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {
  private const val TAG = "MubasherTV"
  private const val MAX_LINES = 250

  private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
      SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
  }

  private val _logs = MutableStateFlow<List<String>>(listOf("[INIT] Mubasher TV logger ready"))
  val logs: StateFlow<List<String>> = _logs.asStateFlow()

  fun log(message: String) {
    val timestamp = timeFormat.get()?.format(Date()) ?: "--:--:--"
    val line = "[$timestamp] $message"
    runCatching { Log.d(TAG, message) }
    _logs.update { current ->
      val next = current + line
      if (next.size > MAX_LINES) next.takeLast(MAX_LINES) else next
    }
  }

  fun logError(context: String, throwable: Throwable) {
    val stack = throwable.stackTraceToString().lines().take(6).joinToString("\n  ")
    val msg = "ERROR [$context]: ${throwable.javaClass.simpleName}: ${throwable.message ?: "no message"}\n  $stack"
    runCatching { Log.e(TAG, context, throwable) }
    log(msg)
  }

  fun clear() {
    _logs.value = listOf("[CLEARED] Log console reset")
  }
}
