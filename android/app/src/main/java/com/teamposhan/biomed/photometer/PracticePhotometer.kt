package com.teamposhan.biomed.photometer

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A device that is not there: answers as the real one does, with made-up numbers.
 * For showing the app with sample data, and for its tests. Never used with a real child's record.
 */
class PracticePhotometer(private val takesMs: Long = 1_400) : Photometer {
    override val link = MutableStateFlow<Link>(Link.Off())
    override val finished = MutableSharedFlow<UrineReading>(extraBufferCapacity = 4)
    private val main = Handler(Looper.getMainLooper())
    private val talk = Conversation()
    private var lamp: Lamp? = null
    private val clear = HashMap<Lamp, Float>()
    private val sample = HashMap<Lamp, Float>()

    /** To see how each refusal of the device looks. */
    var nextError = DeviceError.NONE

    override fun connect() {
        if (link.value !is Link.Off) return
        link.value = Link.Searching
        main.postDelayed({ if (link.value is Link.Searching) { lamp = Lamp.GREEN; tell() } }, takesMs)
    }

    override fun disconnect() { talk.ended(); link.value = Link.Off() }

    override fun ask(command: String) {
        if (link.value !is Link.On) return
        talk.asked(command)
        when (command) {
            "1", "2" -> { lamp = Lamp.entries.first { it.select == command }; tell() }
            DeviceCommand.FORGET -> { clear.clear(); sample.clear(); tell() }
            else -> { tell(busy = true); main.postDelayed({ measure(command) }, takesMs) }
        }
    }

    private fun measure(command: String) {
        if (link.value !is Link.On) return
        val l = lamp ?: return tell(DeviceError.NO_LAMP)
        val error = nextError.also { nextError = DeviceError.NONE }
        when {
            error != DeviceError.NONE -> Unit
            command == DeviceCommand.CLEAR_TUBE -> { clear[l] = if (l == Lamp.GREEN) 21_480f else 18_960f; sample.remove(l) }
            clear[l] == null -> return tell(DeviceError.NEED_CLEAR)
            else -> sample[l] = clear.getValue(l) * if (l == Lamp.GREEN) 0.62f else 0.41f
        }
        tell(error)
    }

    private fun tell(error: DeviceError = DeviceError.NONE, busy: Boolean = false) {
        val l = lamp
        val i0 = clear[l]
        val i = sample[l]
        val state = DeviceState(true, busy, l, error, 8, i0, i, if (i0 != null && i != null) kotlin.math.log10(i0 / i) else null, Lamp.entries.map { it.nm })
        val done = talk.heard(state, System.currentTimeMillis())
        link.value = talk.link!!
        if (done != null) finished.tryEmit(done)
    }
}
