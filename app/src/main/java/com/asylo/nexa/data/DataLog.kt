// DataLog - android.util.Log wrapper that is a no-op in plain JVM unit tests.
package com.asylo.nexa.data

import android.util.Log

/**
 * Unit tests run without `isReturnDefaultValues`, so a bare `Log.w` throws "not mocked". Classes
 * that are tested on the JVM (MessagingEngine, SessionController) log through this instead.
 */
internal object DataLog {
    fun d(tag: String, message: String) = guard { Log.d(tag, message) }
    fun w(tag: String, message: String, error: Throwable? = null) = guard { Log.w(tag, message, error) }
    fun e(tag: String, message: String, error: Throwable? = null) = guard { Log.e(tag, message, error) }

    private inline fun guard(block: () -> Unit) {
        try {
            block()
        } catch (_: RuntimeException) {
            // android.jar stub on the JVM: logging is irrelevant there.
        }
    }
}
