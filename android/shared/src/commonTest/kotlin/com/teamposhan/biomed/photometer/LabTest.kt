package com.teamposhan.biomed.photometer

import kotlin.math.log10
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The device's own rules, written after photometer.ino: run(), measure() and publish().
 * What is in the tube is a share of the light; everything else is done as the device does it.
 */
class DeviceDouble {
    private class Kept { var i0: Float? = null; var i: Float? = null; var od: Float? = null; var gain = 0 }
    private val kept = Lamp.entries.associateWith { Kept() }
    var lamp: Lamp? = null
    var sensor = true
    var measuresDark = true
    var lets: (Lamp) -> Float = { 1f }

    /** Counts at full light, before the tube. Drifts by this factor with every measurement. */
    var bright: (Lamp) -> Float = { if (it == Lamp.GREEN) 24_000f else 19_000f }
    var drift = 1f
    private var faded = 1f
    val commands = ArrayList<String>()

    /** Both messages of a command, as they are sent. */
    fun run(command: String): List<DeviceState> {
        commands += command
        fun tell(error: DeviceError = DeviceError.NONE, busy: Boolean = false): DeviceState {
            val k = kept[lamp]
            return DeviceState(sensor, busy, lamp, error, k?.gain ?: 0, k?.i0, k?.i, k?.od, listOf(515, 590))
        }
        when (command) {
            // The newer code measures the dark here, and says so; the first one answered at once.
            "1", "2" -> { lamp = Lamp.entries.first { it.select == command }; return if (measuresDark) listOf(tell(busy = true), tell()) else listOf(tell()) }
            "r" -> { kept.values.forEach { it.i0 = null; it.i = null; it.od = null }; return listOf(tell()) }
        }
        val first = tell(busy = true)
        val l = lamp ?: return listOf(first, tell(DeviceError.NO_LAMP))
        if (!sensor) return listOf(first, tell(DeviceError.SENSOR))
        val k = kept.getValue(l)
        val blank = command == "i0"
        if (!blank && k.i0 == null) return listOf(first, tell(DeviceError.NEED_CLEAR))
        if (blank) { k.i0 = null; k.i = null; k.od = null; k.gain = 8 } else { k.i = null; k.od = null }
        faded *= drift
        val net = bright(l) * lets(l) * faded
        if (blank) { if (net < 100) return listOf(first, tell(DeviceError.NO_LIGHT)); k.i0 = net } else {
            if (net < 3) return listOf(first, tell(DeviceError.TOO_DARK))
            k.i = net; k.od = log10(k.i0!! / net)
        }
        return listOf(first, tell())
    }
}

class LabTest {
    private var now = 1_000_000L
    private val device = DeviceDouble()
    private val lab = Lab { now }

    /** Sends each command and hands back every message, until there is nothing more to send. */
    private fun play(first: String?): List<UrineReading> {
        var next = first
        var got = emptyList<UrineReading>()
        while (next != null) {
            val messages = device.run(next)
            next = null
            for (m in messages) lab.heard(m).let { a -> a.next?.let { next = it }; if (a.finished.isNotEmpty()) got = a.finished }
        }
        return got
    }

    private fun connected() = apply { lab.heard(device.run("1").last()) }

    @Test fun `both lamps are calibrated with one clear tube and then checked`() {
        connected(); device.commands.clear()
        play(lab.start(Task.CALIBRATE))
        assertEquals(listOf("1", "i0", "i", "2", "i0", "i"), device.commands)
        assertTrue(lab.calibrated && lab.trouble == null && lab.work == null)
        val g = lab.calibrations.getValue(Lamp.GREEN)
        assertEquals(24_000f, g.clear); assertEquals(0f, g.check); assertEquals(8, g.gain); assertEquals(Calibration.Light.STRONG, g.light)
        assertEquals(19_000f, lab.calibrations.getValue(Lamp.YELLOW).clear)
    }

    @Test fun `a sample is measured with both lamps against their own zero`() {
        connected(); play(lab.start(Task.CALIBRATE)); device.commands.clear()
        device.lets = { if (it == Lamp.GREEN) 0.5f else 0.1f }
        val r = play(lab.start(Task.MEASURE))
        assertEquals(listOf("1", "i", "2", "i"), device.commands)
        assertEquals(listOf(Lamp.GREEN, Lamp.YELLOW), r.map { it.lamp })
        assertEquals(0.301f, r[0].density, 0.001f); assertEquals(1f, r[1].density, 0.001f)
        assertEquals(50f, r[0].through, 0.1f); assertEquals(10f, r[1].through, 0.1f)
        assertEquals(12_000f, r[0].sample); assertEquals(590, r[1].nm)
        assertTrue(lab.calibrated, "the zero is still good for the next sample")
    }

    @Test fun `nothing is measured without a zero, after a while or after the device was away`() {
        connected()
        assertNull(lab.start(Task.MEASURE)); assertEquals(DeviceError.NEED_CLEAR, lab.trouble!!.at)
        play(lab.start(Task.CALIBRATE)); assertTrue(lab.calibrated)
        now += Calibration.VALID_MS
        assertTrue(!lab.calibrated); assertNull(lab.start(Task.MEASURE))
        play(lab.start(Task.CALIBRATE)); lab.ended(); connected()
        assertTrue(!lab.calibrated, "the device still knows its zero, but it is not known when it was taken")
    }

    @Test fun `a lamp that is not steady is not accepted`() {
        connected(); device.drift = 0.93f
        play(lab.start(Task.CALIBRATE))
        assertEquals(Trouble.Why.NOT_STEADY, lab.trouble!!.why); assertEquals(Lamp.GREEN, lab.trouble!!.lamp)
        assertTrue(!lab.calibrated && lab.work == null)
        device.drift = 1f
        play(lab.start(Task.CALIBRATE)); assertTrue(lab.calibrated && lab.trouble == null)
    }

    @Test fun `each refusal of the device stops the work and is told`() {
        connected(); device.lets = { if (it == Lamp.YELLOW) 0.001f else 1f }
        play(lab.start(Task.CALIBRATE))
        assertEquals(Trouble(Task.CALIBRATE, Lamp.YELLOW, Trouble.Why.REFUSED, DeviceError.NO_LIGHT), lab.trouble)
        assertTrue(lab.calibrations.isEmpty(), "half a calibration is none")
        device.lets = { 1f }; play(lab.start(Task.CALIBRATE))
        device.lets = { 0.0001f }
        assertTrue(play(lab.start(Task.MEASURE)).isEmpty())
        assertEquals(DeviceError.TOO_DARK, lab.trouble!!.at); assertTrue(lab.calibrated, "the sample was at fault, not the zero")
    }

    @Test fun `a sample brighter than the clear tube means the zero was wrong`() {
        connected(); device.lets = { 0.6f }; play(lab.start(Task.CALIBRATE)); device.lets = { 0.9f }
        assertTrue(play(lab.start(Task.MEASURE)).isEmpty())
        assertEquals(Trouble.Why.BRIGHTER, lab.trouble!!.why); assertTrue(!lab.calibrated)
    }

    @Test fun `another child's sample in the device is never handed on`() {
        connected(); play(lab.start(Task.CALIBRATE)); device.lets = { 0.5f }; play(lab.start(Task.MEASURE))
        lab.ended()
        val old = device.run("2").last()
        assertNotNull(old.density)
        assertTrue(lab.heard(old).finished.isEmpty() && lab.heard(old).next == null)
    }

    @Test fun `messages still on their way are not taken for answers`() {
        connected()
        val first = lab.start(Task.CALIBRATE)!!
        val stray = device.run("1").last()
        assertEquals("i0", device.run(first).map { lab.heard(it).next }.last())
        assertNull(lab.heard(stray).next, "the same as before, and it was never busy")
        val (busy, done) = device.run("i0")
        assertNull(lab.heard(busy).next)
        assertEquals("i", lab.heard(done).next)
    }

    @Test fun `a lost busy message does not hold it up`() {
        connected()
        assertEquals("i0", lab.heard(device.run(lab.start(Task.CALIBRATE)!!).last()).next)
        assertEquals("i", lab.heard(device.run("i0").last()).next)
    }

    @Test fun `silence and a sensor that goes away end the work`() {
        connected(); lab.start(Task.CALIBRATE); lab.silent()
        assertEquals(Trouble.Why.SILENT, lab.trouble!!.why); assertNull(lab.work)
        play(lab.start(Task.CALIBRATE)); assertTrue(lab.calibrated)
        device.sensor = false; lab.heard(device.run("1").last())
        assertTrue(!lab.calibrated); assertNull(lab.start(Task.CALIBRATE)); assertEquals(DeviceError.SENSOR, lab.trouble!!.at)
    }

    @Test fun `only one thing is done at a time and the steps are counted`() {
        connected()
        val c = lab.start(Task.CALIBRATE)!!
        assertNull(lab.start(Task.CALIBRATE)); assertNull(lab.start(Task.MEASURE))
        val seen = ArrayList<Work>()
        var next: String? = c
        while (next != null) { lab.work?.let { seen += it }; val m = device.run(next); next = null; m.forEach { s -> lab.heard(s).next?.let { next = it } } }
        assertEquals((0..5).toList(), seen.map { it.step }); assertTrue(seen.all { it.steps == 6 })
        assertEquals(listOf(Work.Doing.DARK, Work.Doing.LIGHT, Work.Doing.CHECK).let { it + it }, seen.map { it.doing })
    }

    @Test fun `asked for while the device is busy, it begins when the device rests`() {
        val (busy, rests) = device.run("2")
        lab.heard(busy)
        assertNull(lab.start(Task.CALIBRATE)); assertNull(lab.trouble)
        assertEquals(Task.CALIBRATE, lab.link()!!.work!!.task, "the touch is not lost")
        val first = lab.heard(rests).next
        assertEquals("1", first); play(first)
        assertTrue(lab.calibrated)
    }

    @Test fun `the first version of the device still works`() {
        device.measuresDark = false
        connected(); play(lab.start(Task.CALIBRATE)); assertTrue(lab.calibrated)
        device.lets = { 0.5f }
        assertEquals(2, play(lab.start(Task.MEASURE)).size)
    }

    /** Hears and answers for [turns] commands; the readings of a measurement, if one was finished on the way. */
    private fun live(first: String?, turns: Int): Pair<String?, List<UrineReading>> {
        var next = first
        var got = emptyList<UrineReading>()
        repeat(turns) {
            val messages = device.run(next ?: return next to got)
            next = null
            now += 700
            for (m in messages) lab.heard(m).let { a -> a.next?.let { next = it }; if (a.finished.isNotEmpty()) got = a.finished }
        }
        return next to got
    }

    @Test fun `watched live the numbers keep coming and follow what is in the device`() {
        connected(); play(lab.start(Task.CALIBRATE)); val zero = lab.calibrations
        var (next, _) = live(lab.watch(Lamp.GREEN), 10)
        assertTrue(lab.link()!!.live!!.points.size >= 8)
        assertEquals(0f, lab.link()!!.live!!.points.last().density!!, 0.001f)
        device.lets = { 0.5f }
        next = live(next, 3).first
        assertEquals(0.301f, lab.link()!!.live!!.points.last().density!!, 0.001f, "the tube was changed while watching")
        next = live(next, 200).first
        val points = lab.link()!!.live!!.points
        assertTrue(points.size in 30..45 && points.last().at - points.first().at <= Lab.LIVE_MS, "${points.size}")
        assertEquals(zero, lab.calibrations); assertTrue(device.commands.count { it == "i0" } == 2, "watching never takes a new zero")
        lab.watch(null); val sent = device.commands.size
        live(next, 5); assertEquals(sent + 1, device.commands.size, "only what was on its way"); assertNull(lab.link()!!.live)
    }

    @Test fun `a measurement goes before watching, and watching goes on after it`() {
        connected(); play(lab.start(Task.CALIBRATE)); device.lets = { 0.25f }
        val (next, _) = live(lab.watch(Lamp.GREEN), 4)
        val before = lab.link()!!.live!!.points.size
        assertNull(lab.start(Task.MEASURE), "a reading is on its way"); assertNotNull(lab.link()!!.work)
        val (after, got) = live(next, 8)
        assertEquals(listOf(Lamp.GREEN, Lamp.YELLOW), got.map { it.lamp }); assertTrue(got.all { kotlin.math.abs(it.density - 0.602f) < 0.001f })
        live(after, 3)
        assertNull(lab.work); assertTrue(lab.link()!!.live!!.points.size > before)
    }

    @Test fun `without a calibration it is watched against what was there first`() {
        connected(); device.lets = { 0.001f }
        var (next, _) = live(lab.watch(Lamp.YELLOW), 3)
        assertEquals(DeviceError.NO_LIGHT, lab.link()!!.live!!.error); assertEquals(emptyList(), lab.link()!!.live!!.points)
        device.lets = { 0.8f }; next = live(next, 4).first
        assertTrue(lab.link()!!.live!!.points.isNotEmpty()); assertTrue(!lab.calibrated)
        device.lets = { 0.0001f }; next = live(next, 1).first
        assertEquals(LivePoint(now, 0f, null), lab.link()!!.live!!.points.last(), "dark is the floor of the graph, not a gap")
        assertEquals("i", next)
    }

    @Test fun `refresh measures every value anew, and is no calibration`() {
        connected(); play(lab.start(Task.CALIBRATE)); var next = live(lab.watch(Lamp.GREEN), 5).first
        device.commands.clear(); assertNull(lab.refresh(), "one is on its way")
        assertEquals(Live(Lamp.GREEN, fetching = setOf(Value.CLEAR, Value.SAMPLE)), lab.link()!!.live)
        device.lets = { 0.5f }
        next = live(next, 5).first
        assertEquals(listOf("i", "1", "i0", "i", "i"), device.commands)
        assertEquals(12_000f, lab.lamps.getValue(Lamp.GREEN).clear); assertEquals(emptySet(), lab.link()!!.live!!.fetching)
        assertTrue(!lab.calibrated && Lamp.YELLOW in lab.calibrations, "nobody said that it was the clear tube")
        live(next, 5); assertTrue(Lamp.GREEN !in lab.calibrations)
    }

    @Test fun `one value can be measured without the other`() {
        connected(); play(lab.start(Task.CALIBRATE)); val before = lab.calibrations; var next = live(lab.watch(Lamp.GREEN), 4).first
        device.commands.clear(); device.lets = { 0.5f }
        assertNull(lab.fetch(Value.SAMPLE)); assertEquals(setOf(Value.SAMPLE), lab.link()!!.live!!.fetching)
        next = live(next, 1).first
        assertEquals(setOf(Value.SAMPLE), lab.link()!!.live!!.fetching, "that one had begun before the touch")
        next = live(next, 1).first
        assertEquals(emptySet(), lab.link()!!.live!!.fetching); assertEquals(listOf("i", "i"), device.commands); assertEquals(before, lab.calibrations)

        // With the clear tube in, a touch on the zero calibrates this lamp.
        device.lets = { 1f }; device.bright = { 20_000f }; device.commands.clear()
        lab.fetch(Value.CLEAR); next = live(next, 3).first
        assertEquals(listOf("i", "i0", "i"), device.commands); assertEquals(20_000f, lab.calibrations.getValue(Lamp.GREEN).clear); assertTrue(lab.calibrated)
        live(next, 20); assertEquals(1, device.commands.count { it == "i0" })
    }

    @Test fun `a zero asked for by touch never comes after a calibration`() {
        connected(); val next = live(lab.watch(Lamp.GREEN), 3).first
        lab.fetch(Value.CLEAR); lab.start(Task.CALIBRATE); device.commands.clear()
        live(next, 14)
        assertEquals(listOf("i", "1", "i0", "i", "2", "i0", "i", "1", "i"), device.commands.take(9)); assertEquals(2, device.commands.count { it == "i0" }); assertTrue(lab.calibrated)
    }

    @Test fun `an unsteady light does not calibrate by touch`() {
        connected(); var next = live(lab.watch(Lamp.GREEN), 3).first
        device.drift = 0.8f; lab.fetch(Value.CLEAR); next = live(next, 6).first
        assertTrue(Lamp.GREEN !in lab.calibrations); assertNotNull(next)
    }

    @Test fun `choosing the other light switches the lamp at once`() {
        connected(); var next = live(lab.watch(Lamp.GREEN), 4).first
        assertEquals(Lamp.GREEN, device.lamp); device.commands.clear()
        // As the drawer does it: the old one ends, the new one begins, and a reading is still on its way.
        lab.watch(null); assertNull(lab.watch(Lamp.YELLOW))
        next = live(next, 2).first
        assertEquals(listOf("i", "2"), device.commands); assertEquals(Lamp.YELLOW, device.lamp)
        next = live(next, 3).first
        assertTrue(lab.link()!!.live!!.points.isNotEmpty() && lab.state!!.lamp == Lamp.YELLOW)
        lab.watch(null); lab.watch(Lamp.GREEN); live(next, 2); assertEquals(Lamp.GREEN, device.lamp)
    }

    @Test fun `in the urine test nothing is measured without a touch, and a touched sample is kept`() {
        connected(); device.commands.clear()
        assertNull(lab.watch(Lamp.GREEN, running = false, keep = true)); assertNull(lab.fetch(Value.SAMPLE))
        assertEquals(DeviceError.NEED_CLEAR, lab.link()!!.live!!.error); assertEquals(emptyList(), device.commands)
        var (next, got) = live(lab.fetch(Value.CLEAR), 9)
        assertNull(next, "it rests"); assertEquals(listOf("i0", "i"), device.commands); assertTrue(got.isEmpty() && Lamp.GREEN in lab.calibrations && lab.touched.isEmpty())
        device.lets = { 0.5f }; live(lab.fetch(Value.SAMPLE), 9).let { next = it.first; got = it.second }
        assertEquals(0.301f, got.single().density, 0.001f); assertEquals(0.301f, lab.touched.getValue(Lamp.GREEN).density!!, 0.001f); assertEquals(listOf("i0", "i", "i"), device.commands)
        // A brighter sample cannot be: it is said, and not kept.
        device.lets = { 1.4f }; assertTrue(live(lab.fetch(Value.SAMPLE), 9).second.isEmpty()); assertEquals(Trouble.Why.BRIGHTER, lab.trouble!!.why)
        // In the drawer the same touch keeps nothing.
        device.lets = { 0.5f }; next = lab.watch(Lamp.GREEN); lab.fetch(Value.SAMPLE); assertTrue(live(next, 6).second.isEmpty())
    }

    @Test fun `an old zero does not make a result`() {
        connected(); lab.watch(Lamp.GREEN, running = false, keep = true); live(lab.fetch(Value.CLEAR), 5)
        now += Calibration.VALID_MS; device.lets = { 0.5f }
        assertTrue(live(lab.fetch(Value.SAMPLE), 5).second.isEmpty()); assertNotNull(lab.touched[Lamp.GREEN])
    }

    @Test fun `silence and a lost connection do not end the watching`() {
        connected(); play(lab.start(Task.CALIBRATE))
        assertEquals("1", lab.watch(Lamp.GREEN)); assertTrue(lab.waiting)
        assertNull(lab.watch(Lamp.GREEN), "asked once is enough")
        assertEquals("1", lab.silent()); assertNull(lab.trouble)
        lab.ended(); assertTrue(!lab.waiting)
        assertNotNull(lab.heard(device.run("2").last()).next)
    }

    @Test fun `little light is noted`() {
        connected(); device.bright = { 900f }; play(lab.start(Task.CALIBRATE))
        assertTrue(lab.calibrated); assertEquals(Calibration.Light.WEAK, lab.calibrations.getValue(Lamp.GREEN).light)
    }
}
