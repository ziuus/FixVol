package com.fixvol.app.audio

// Keep the registered callback only after Android accepts registration. The same
// state machine is exercised with fake callbacks in JVM tests.
internal class PlaybackCallbackRegistration<T : Any> {
    private var callback: T? = null
    val isRegistered: Boolean get() = callback != null

    fun start(create: () -> T, register: ((T) -> Unit)?, onFailure: (Exception) -> Unit): Boolean {
        if (callback != null) return true
        if (register == null) return false
        return try {
            val candidate = create()
            register(candidate)
            callback = candidate
            true
        } catch (e: Exception) {
            onFailure(e)
            false
        }
    }

    fun stop(unregister: (T) -> Unit, onFailure: (Exception) -> Unit) {
        val registered = callback ?: return
        try {
            unregister(registered)
        } catch (e: Exception) {
            onFailure(e)
        } finally {
            callback = null
        }
    }
}
