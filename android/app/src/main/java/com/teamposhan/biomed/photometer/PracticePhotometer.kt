package com.teamposhan.biomed.photometer

import android.os.Handler
import android.os.Looper
import kotlin.math.log10
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A device that is not there: answers as the real one does, with made-up numbers.
 * For showing the app with sample data, and for its tests. Never used with a real child's record.
 */
class PracticePhotometer(private val takesMs: Long = 900, private val clock: () -> Long = System::currentTimeMillis) : Photometer {
    override val link = MutableStateFlow<Link>(Link.Off())
    override val finished = MutableSharedFlow<List<UrineReading>>(extraBufferCapacity = 4)
    private val main = Handler(Looper.getMainLooper())
    private val lab = Lab(clock)
    private var lamp = Lamp.GREEN
    private var count = 0
    private var checked = true
    private val clear = HashMap<Lamp, Float>()
    private val sample = HashMap<Lamp, Float>()

    /** To see how each refusal of the device looks. */
    var nextError = DeviceError.NONE

    override fun connect() {
        if (link.value !is Link.Off) return
        link.value = Link.Searching
        main.postDelayed({ if (link.value is Link.Searching) hear(state()) }, takesMs)
    }

    override fun disconnect() { lab.ended(); link.value = Link.Off() }

    override fun start(task: Task) {
        if (link.value !is Link.On) return
        val first = lab.start(task)
        lab.link()?.let { link.value = it }
        if (first != null) run(first)
    }

    override fun watch(lamp: Lamp?, running: Boolean, keep: Boolean) = begin(lab.watch(lamp, running, keep))
    override fun refresh() = begin(lab.refresh())
    override fun fetch(value: Value) = begin(lab.fetch(value))
    private fun begin(first: String?) { if (link.value is Link.On) lab.link()?.let { link.value = it }; if (first != null) run(first) }

    private fun run(command: String) {
        if (command == "1" || command == "2") { lamp = Lamp.entries.first { it.select == command }; hear(state(busy = true)); main.postDelayed({ hear(state()) }, takesMs); return }
        hear(state(busy = true))
        main.postDelayed({
            val error = nextError.also { nextError = DeviceError.NONE }
            if (error == DeviceError.NONE) {
                if (command == DeviceCommand.CLEAR_TUBE) { clear[lamp] = if (lamp == Lamp.GREEN) 21_480f else 18_960f; sample.remove(lamp); checked = false }
                else {
                    // Watched live it moves a little, as a real one does.
                    // The first reading after a zero is still of the clear tube.
                    val sameTube = lab.work?.task == Task.CALIBRATE || lab.work == null && !checked
                    checked = true
                    val sway = if (lab.work == null && !sameTube) 0.03f * sin(count++ * 0.7f) else 0f
                    sample[lamp] = clear.getValue(lamp) * (sway + if (sameTube) 1f else if (lamp == Lamp.GREEN) 0.62f else 0.41f)
                }
            }
            hear(state(error))
        }, takesMs)
    }

    private fun state(error: DeviceError = DeviceError.NONE, busy: Boolean = false): DeviceState {
        val i0 = clear[lamp]
        val i = sample[lamp].takeIf { !busy }
        return DeviceState(true, busy, lamp, error, 8, i0, i, if (i0 != null && i != null) log10(i0 / i) else null, Lamp.entries.map { it.nm })
    }

    private fun hear(state: DeviceState) {
        if (link.value is Link.Off) return
        val answer = lab.heard(state)
        lab.link()?.let { link.value = it }
        if (answer.finished.isNotEmpty()) finished.tryEmit(answer.finished.map { it.copy(at = System.currentTimeMillis()) })
        answer.next?.let(::run)
    }
}
