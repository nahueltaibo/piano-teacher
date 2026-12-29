package com.nahueltaibo.pianoteacher.listen

import android.Manifest.permission.RECORD_AUDIO
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What the app hears: the cable when a piano is plugged in, the microphone otherwise. */
class Piano(private val context: Context) : Ear {
    var mic by mutableStateOf(MicState.OFF)
        private set
    var cable by mutableStateOf(false)
        private set
    var cableStatus by mutableStateOf("")
        private set
    val hears get() = cable || mic == MicState.ON

    /** Gets the keys struck and when, in seconds on System.nanoTime's clock. Called on the main thread. */
    var listener: ((IntArray, Double) -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())
    private val micInput = MicInput(context, this)
    private val midiInput = MidiInput(context, this)
    private var running = false

    val micAllowed get() = context.checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED

    fun start() {
        if (running) return
        running = true
        midiInput.start()
        tryMic()
    }

    fun stop() {
        running = false
        micInput.stop()
        midiInput.stop()
    }

    fun tryMic() {
        if (!running || cable) return
        if (micAllowed) micInput.start() else mic = MicState.NOT_ALLOWED
    }

    fun tryCable() = midiInput.retry()

    /** Tells the microphone which keys to listen for. It confirms notes better than it names them. */
    fun expect(keys: Set<Int>) = micInput.expect(keys.toIntArray())

    override fun heard(midi: IntArray, cable: Boolean, at: Double, now: Double) {
        main.post { if (cable == this.cable) listener?.invoke(midi, at) }
    }

    override fun mic(state: MicState) { main.post { mic = state } }

    override fun cableOn(on: Boolean) {
        main.post {
            if (cable == on) return@post
            cable = on
            if (!on) tryMic() else if (mic != MicState.BROKEN) micInput.stop()
        }
    }

    override fun cableStatus(status: String) { main.post { cableStatus = status } }
}
