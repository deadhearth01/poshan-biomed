package com.teamposhan.biomed.photometer

import com.teamposhan.biomed.text.tr
import kotlin.math.abs

/** What is done with the tube that stands in the device, for both lamps one after the other. */
enum class Task { CALIBRATE, MEASURE }

/**
 * One lamp's zero: the light through the clear tube, which every sample is compared with.
 *
 * @param check the optical density of that same clear tube measured once more. Nothing has
 *  changed, so it should be nought; how far it is off is how far a sample could be off.
 */
data class Calibration(val lamp: Lamp, val clear: Float, val gain: Int, val check: Float, val at: Long) {
    enum class Light { STRONG, WEAK }

    /**
     * The device picks its gain so that the clear tube reaches 38 to 75 of every hundred counts
     * of its 36,000. Much less even at the highest gain means hardly any light arrives: the
     * numbers then tremble, and a dark sample cannot be told from a darker one.
     */
    val light get() = if (clear < WEAK) Light.WEAK else Light.STRONG

    fun fresh(now: Long) = now - at < VALID_MS

    companion object {
        const val WEAK = 2_000f

        /** Measured twice without touching anything, a steady lamp agrees with itself far better than this. */
        const val STEADY = 0.02f

        /** Lamps and rooms change; after this long the zero is taken anew. */
        const val VALID_MS = 30 * 60_000L
    }
}

/** Why a calibration or a measurement stopped, and what to do about it. */
data class Trouble(val task: Task, val lamp: Lamp?, val why: Why, val at: DeviceError = DeviceError.NONE) {
    enum class Why { REFUSED, NOT_STEADY, BRIGHTER, SILENT }

    val said: String
        get() = when (why) {
            Why.REFUSED -> at.said
            Why.NOT_STEADY -> tr("The light was not steady. Close the lid fully, leave the device still for a minute and calibrate again.")
            Why.BRIGHTER -> tr("More light came through the sample than through the clear tube. Wipe both tubes and calibrate again.")
            Why.SILENT -> tr("The device did not answer. Try again.")
        }
}

/** How far the work is. [step] of [steps] counts what the device has finished. */
data class Work(val task: Task, val lamp: Lamp, val doing: Doing, val step: Int, val steps: Int) {
    /** The dark is measured with the lamp off, each time a lamp is chosen; it takes the device about three seconds. */
    enum class Doing { DARK, LIGHT, CHECK }
}

/** One reading while watching: the light that came through, and the density if there was enough light to tell. */
data class LivePoint(val at: Long, val sample: Float, val density: Float?)

/** What is seen while somebody watches the device live, with one lamp. Never kept with a visit. */
data class Live(
    val lamp: Lamp,
    val points: List<LivePoint> = emptyList(),
    val error: DeviceError = DeviceError.NONE,
    /** What was asked for by touch and is not there yet. */
    val fetching: Set<Value> = emptySet(),
)

/** The two values the device measures; the others are worked out from them. */
enum class Value { CLEAR, SAMPLE }

/**
 * Leads the device through a calibration or a measurement and follows what it says.
 *
 * What its code asks for, and so the order here:
 *  - a lamp has to be chosen before anything is measured with it, and choosing it measures the
 *    dark with the lid as it is then; so it is chosen anew for every tube;
 *  - each lamp has a zero of its own, and choosing the gain is part of taking it;
 *  - a sample is measured with the gain of the zero, so it needs one first;
 *  - a new zero wipes the old sample of that lamp;
 *  - while it measures it says "busy", and it drops commands when more than four wait.
 *
 * So one command is sent, its answer awaited, and only then the next. The clear tube goes in
 * once and is measured with both lamps, then the sample likewise.
 *
 * The device remembers its last sample until it is told to forget, and that may have been
 * another child's. Only what was asked for here is handed on.
 *
 * The device measures only when it is told to and is silent in between. So while somebody
 * watches it live, a sample is asked for again as soon as the last one is there. A calibration
 * or a measurement always goes first, and watching never takes a new zero by itself once there is
 * a calibration: that would quietly change what every sample is compared with. Only a touch does.
 */
class Lab(private val clock: () -> Long) {
    private enum class Act { CHOOSE, ZERO, CHECK, SAMPLE }
    private class Step(val lamp: Lamp, val act: Act) {
        val command get() = when (act) { Act.CHOOSE -> lamp.select; Act.ZERO -> DeviceCommand.CLEAR_TUBE; Act.CHECK, Act.SAMPLE -> DeviceCommand.SAMPLE }
    }

    var state: DeviceState? = null
        private set
    var lamps: Map<Lamp, DeviceState> = emptyMap()
        private set
    var work: Work? = null
        private set
    var trouble: Trouble? = null
        private set
    var calibrations: Map<Lamp, Calibration> = emptyMap()
        private set

    /** The zero is there for both lamps, recent, and this device has not been away since. */
    val calibrated: Boolean get() = Lamp.entries.all { calibrations[it]?.fresh(clock()) == true }

    private var task = Task.CALIBRATE

    /** Asked for while the device was still busy with something else: begun as soon as it rests. */
    private var next: Task? = null
    private var steps: List<Step> = emptyList()
    private var at = 0
    private var sawBusy = false
    private var before: DeviceState? = null
    private val taken = ArrayList<UrineReading>()

    /** The lamp somebody watches live; null when nobody does. */
    private var watched: Lamp? = null

    /** Over and over; otherwise a value is measured only when it is touched. */
    private var running = true

    /** A touched sample is a result, if its lamp is calibrated. In the urine test, not in the drawer. */
    private var keep = false

    /** The last sample measured by touch for each lamp, until a new zero makes it meaningless. */
    var touched: Map<Lamp, LivePoint> = emptyMap()
        private set
    private var live: Live? = null

    /** The zero that is only for watching no longer fits: too much light for it, or it is to be taken again. */
    private var tooBright = false
    private var renew = false

    /** What was asked for by touch; the one of them the command under way is for. */
    private val wishes = LinkedHashSet<Value>()
    private var serving: Value? = null

    /** The zero was asked for alone, so with the clear tube in: it calibrates this lamp, if the next reading agrees with it. */
    private var onPurpose = false
    private var toCheck = false
    private fun drop() { wishes.clear(); serving = null; renew = false; onPurpose = false; toCheck = false; live = live?.copy(fetching = emptySet()) }

    /** The command of watching that has not been answered yet. */
    private var asked: String? = null

    /** An answer is awaited, so silence means that something is wrong. */
    val waiting: Boolean get() = work != null || asked != null

    /** Watches with [lamp] from now on, or no more; the first command, if it can begin at once. */
    fun watch(lamp: Lamp?, running: Boolean = true, keep: Boolean = false): String? {
        this.running = running
        this.keep = keep
        if (lamp != watched) { watched = lamp; tooBright = false; drop(); live = lamp?.let { Live(it) } }
        return follow()
    }

    /**
     * Measures everything anew: the dark, by choosing the lamp again as the device's own
     * instructions ask after the lid or the light in the room has changed, then the zero, then the
     * sample. What stands in the device is not known, so this is no calibration, and ends one.
     */
    fun refresh(): String? {
        val lamp = watched ?: return null
        drop()
        renew = true
        wishes += Value.entries
        live = Live(lamp, fetching = wishes.toSet())
        return follow()
    }

    /** Measures one value anew and leaves the other. */
    fun fetch(value: Value): String? {
        if (watched == null) return null
        if (value == Value.CLEAR && value !in wishes) onPurpose = true
        wishes += value
        live = live?.copy(fetching = wishes.toSet())
        return follow()
    }

    private fun follow(): String? {
        val s = state ?: return null
        val lamp = watched ?: return null
        if (waiting || s.busy || !s.sensorOk) return null
        val command = when {
            s.lamp != lamp || renew -> lamp.select.also { renew = false }
            Value.CLEAR in wishes -> DeviceCommand.CLEAR_TUBE.also { calibrations = calibrations - lamp; toCheck = false }
            !running && wishes.isEmpty() && !toCheck -> return null
            // Asked for a sample with nothing to compare it with: said, and not guessed.
            !running && s.clear == null -> { drop(); live = live?.copy(error = DeviceError.NEED_CLEAR); return null }
            // Without a zero the device measures nothing. If it lost the one of the calibration, that is over.
            s.clear == null -> DeviceCommand.CLEAR_TUBE.also { calibrations = calibrations - lamp }
            running && tooBright && lamp !in calibrations -> DeviceCommand.CLEAR_TUBE
            else -> DeviceCommand.SAMPLE
        }
        asked = command
        serving = (if (command == DeviceCommand.CLEAR_TUBE) Value.CLEAR else if (command == DeviceCommand.SAMPLE) Value.SAMPLE else null)?.takeIf { it in wishes }
        sawBusy = false
        before = s
        return command
    }

    /** @return a sample that is to be kept with the visit */
    private fun seen(s: DeviceState): UrineReading? {
        val command = asked ?: return null
        val old = before
        // Still on its way: the message is from before.
        if (!sawBusy && old != null && s.lamp == old.lamp && s.clear == old.clear && s.sample == old.sample && s.error == old.error) return null
        asked = null
        val now = live ?: return null
        if (s.lamp != now.lamp) return null
        val byTouch = serving == Value.SAMPLE
        if (command == DeviceCommand.CLEAR_TUBE) touched = touched - now.lamp
        if (command != now.lamp.select) tooBright = s.error == DeviceError.SATURATED
        if (serving == Value.CLEAR) { toCheck = onPurpose && s.clear != null; onPurpose = false }
        serving?.let { wishes -= it }
        serving = null
        if (command == DeviceCommand.SAMPLE && toCheck) {
            toCheck = false
            if (s.clear != null && s.density != null && abs(s.density) <= Calibration.STEADY) calibrations = calibrations + (now.lamp to Calibration(now.lamp, s.clear, s.gain, s.density, clock()))
        }
        val point = when {
            command != DeviceCommand.SAMPLE -> null
            s.sample != null -> LivePoint(clock(), s.sample, s.density)
            s.error == DeviceError.TOO_DARK -> LivePoint(clock(), 0f, null)
            else -> null
        }
        live = now.copy(points = if (point == null) now.points else now.points.filter { point.at - it.at <= LIVE_MS } + point, error = s.error, fetching = wishes.toSet())
        if (!byTouch || point == null) return null
        touched = touched + (now.lamp to point)
        val density = s.density
        if (!keep || density == null || s.clear == null || s.sample == null || calibrations[now.lamp]?.fresh(clock()) != true) return null
        if (density < -Calibration.STEADY) { trouble = Trouble(Task.MEASURE, now.lamp, Trouble.Why.BRIGHTER); return null }
        trouble = null
        return UrineReading(now.lamp, s.nmOf(now.lamp), s.clear, s.sample, density, s.gain, clock())
    }

    /** Begins; the first command, or null if it cannot begin now. */
    fun start(wanted: Task): String? {
        val s = state ?: return null
        if (work != null) return null
        if (s.busy || asked != null) { next = wanted; return null }
        next = null
        if (!s.sensorOk) { trouble = Trouble(wanted, null, Trouble.Why.REFUSED, DeviceError.SENSOR); return null }
        if (wanted == Task.MEASURE && !calibrated) { trouble = Trouble(wanted, null, Trouble.Why.REFUSED, DeviceError.NEED_CLEAR); return null }
        task = wanted
        trouble = null
        // A zero that was still asked for must not come after a calibration.
        drop()
        taken.clear()
        steps = Lamp.entries.flatMap { l -> if (wanted == Task.CALIBRATE) listOf(Step(l, Act.CHOOSE), Step(l, Act.ZERO), Step(l, Act.CHECK)) else listOf(Step(l, Act.CHOOSE), Step(l, Act.SAMPLE)) }
        if (wanted == Task.CALIBRATE) { calibrations = emptyMap(); touched = emptyMap() }
        at = 0
        return begin()
    }

    private fun begin(): String {
        val step = steps[at]
        sawBusy = false
        before = state
        work = Work(task, step.lamp, when (step.act) { Act.CHOOSE -> Work.Doing.DARK; Act.CHECK -> Work.Doing.CHECK; else -> Work.Doing.LIGHT }, at, steps.size)
        return step.command
    }

    /** What came of one message: the next command to send, and the readings of a measurement that is complete. */
    class Answer(val next: String? = null, val finished: List<UrineReading> = emptyList())

    fun heard(s: DeviceState): Answer = lead(s).let { if (it.next != null) it else Answer(follow(), it.finished) }

    private fun lead(s: DeviceState): Answer {
        state = s
        s.lamp?.let { lamps = lamps + (it to s) }
        if (!s.sensorOk) {
            // Its readings may be from before the sensor was away.
            calibrations = emptyMap()
            next = null
            asked = null
            if (work != null) stop(Trouble.Why.REFUSED, DeviceError.SENSOR)
            return Answer()
        }
        if (work == null) {
            if (s.busy) { sawBusy = true; return Answer() }
            val kept = seen(s)
            return Answer(if (asked == null) next?.let(::start) else null, listOfNotNull(kept))
        }
        val step = steps[at]
        if (s.busy) { sawBusy = true; return Answer() }
        if (s.lamp != step.lamp) return Answer()
        if (step.act == Act.CHOOSE) { if (s.error != DeviceError.NONE) { stop(Trouble.Why.REFUSED, s.error); return Answer() }; return onward() }
        // An answer, and not a message that was still on its way: it was busy, or something is different.
        val old = before
        if (!sawBusy && old != null && s.clear == old.clear && s.sample == old.sample && s.error == old.error) return Answer()
        if (s.error != DeviceError.NONE) { stop(Trouble.Why.REFUSED, s.error); return Answer() }
        when (step.act) {
            // A new zero wipes the old sample; one that is still there belongs to an older message.
            Act.ZERO -> if (s.clear == null || s.sample != null) { stop(Trouble.Why.REFUSED, DeviceError.OTHER); return Answer() }
            Act.CHECK -> {
                val clear = s.clear
                val off = s.density
                if (clear == null || off == null) { stop(Trouble.Why.REFUSED, DeviceError.OTHER); return Answer() }
                if (abs(off) > Calibration.STEADY) { stop(Trouble.Why.NOT_STEADY); return Answer() }
                calibrations = calibrations + (step.lamp to Calibration(step.lamp, clear, s.gain, off, clock()))
            }
            Act.SAMPLE -> {
                val clear = s.clear
                val sample = s.sample
                val density = s.density
                if (clear == null || sample == null || density == null) { stop(Trouble.Why.REFUSED, DeviceError.OTHER); return Answer() }
                if (density < -Calibration.STEADY) { calibrations = emptyMap(); stop(Trouble.Why.BRIGHTER); return Answer() }
                taken += UrineReading(step.lamp, s.nmOf(step.lamp), clear, sample, density, s.gain, clock())
            }
            Act.CHOOSE -> Unit
        }
        return onward()
    }

    private fun onward(): Answer {
        at++
        if (at < steps.size) return Answer(begin())
        work = null
        return Answer(finished = if (task == Task.MEASURE) taken.toList() else emptyList())
    }

    /** Called when the device has said nothing for longer than any measurement takes; what to try next. */
    fun silent(): String? {
        if (work != null) stop(Trouble.Why.SILENT)
        asked = null
        return next?.let(::start) ?: follow()
    }

    private fun stop(why: Trouble.Why, error: DeviceError = DeviceError.NONE) {
        val step = steps.getOrNull(at)
        trouble = Trouble(task, step?.lamp, why, error)
        if (task == Task.CALIBRATE) calibrations = emptyMap()
        work = null
        taken.clear()
    }

    /**
     * A command sent by hand from the developer's options. Not while a measurement runs, which it
     * would spoil; and a zero that was not taken by a calibration is none.
     */
    fun byHand(command: String): Boolean {
        if (work != null) return false
        if (command == DeviceCommand.CLEAR_TUBE || command == DeviceCommand.FORGET) calibrations = emptyMap()
        return true
    }

    /** The connection ended. What the device was calibrated to is not known any more when it comes back. */
    fun ended() {
        state = null; lamps = emptyMap(); work = null; next = null; trouble = null; calibrations = emptyMap(); taken.clear()
        // Whoever watches goes on watching when it comes back, from an empty graph.
        asked = null; tooBright = false; touched = emptyMap(); drop(); live = watched?.let { Live(it) }
    }

    fun link(): Link.On? = state?.let { Link.On(it, lamps, work ?: next?.let { t -> Work(t, Lamp.GREEN, Work.Doing.DARK, 0, 6) }, trouble, calibrations, calibrated, live, touched) }

    companion object {
        /** How far back the live graph goes. */
        const val LIVE_MS = 30_000L
    }
}
