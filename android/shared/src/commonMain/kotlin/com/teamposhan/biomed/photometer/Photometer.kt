package com.teamposhan.biomed.photometer

import com.teamposhan.biomed.text.tr
import kotlin.math.pow
import kotlinx.serialization.Serializable

/** The two lights of the photometer. The device tells the wavelengths itself; these are what it is built with. */
enum class Lamp(val channel: Int, val nm: Int) {
    GREEN(1, 590), YELLOW(2, 515);

    val select get() = channel.toString()
}

/** What can go wrong, as the device numbers it. */
enum class DeviceError(val code: Int) {
    NONE(0), SENSOR(1), SATURATED(2), NEED_CLEAR(3), NO_LIGHT(4), TOO_DARK(5), NO_LAMP(6), OTHER(-1);

    val said: String
        get() = when (this) {
            NONE -> ""
            SENSOR -> tr("The device cannot find its light sensor. Check its wires.")
            SATURATED -> tr("Too much light gets in. Close the lid and try again.")
            NEED_CLEAR -> tr("Measure the clear tube first.")
            NO_LIGHT -> tr("No light comes through the clear tube. Check that it is in straight and the lamp is on.")
            TOO_DARK -> tr("Almost no light comes through the sample. Check the tube and try again.")
            NO_LAMP -> tr("Choose a light first.")
            OTHER -> tr("The device could not measure. Try again.")
        }
}

/**
 * One message of the device (tools and wiring: docs/11-photometer.md). It sends one after every
 * command, for the lamp that is chosen. Intensities are sensor counts with the dark taken off.
 */
data class DeviceState(
    val sensorOk: Boolean,
    val busy: Boolean,
    /** Null while no lamp is chosen. */
    val lamp: Lamp?,
    val error: DeviceError,
    val gain: Int,
    /** Light through the clear tube, I0; null until measured. */
    val clear: Float?,
    /** Light through the sample, I. */
    val sample: Float?,
    /** log10(I0 / I), worked out by the device. */
    val density: Float?,
    val nm: List<Int>,
) {
    fun nmOf(lamp: Lamp) = nm.getOrNull(lamp.channel - 1)?.takeIf { it in 300..1_100 } ?: lamp.nm

    companion object {
        const val SIZE = 20

        /** Twenty bytes, little end first: flags, lamp, error, gain, three floats, two wavelengths. Null if it is something else. */
        fun decode(b: ByteArray): DeviceState? {
            if (b.size < SIZE) return null
            fun u8(i: Int) = b[i].toInt() and 0xFF
            fun u16(i: Int) = u8(i) or (u8(i + 1) shl 8)
            fun f32(i: Int) = Float.fromBits(u16(i) or (u16(i + 2) shl 16)).takeIf { it.isFinite() }
            return DeviceState(
                sensorOk = u8(0) and 1 != 0, busy = u8(0) and 2 != 0,
                lamp = Lamp.entries.firstOrNull { it.channel == u8(1) },
                error = DeviceError.entries.firstOrNull { it.code == u8(2) } ?: DeviceError.OTHER,
                gain = u8(3), clear = f32(4), sample = f32(8), density = f32(12), nm = listOf(u16(16), u16(18)),
            )
        }
    }
}

/** What the app can ask of the device. */
object DeviceCommand {
    const val CLEAR_TUBE = "i0"
    const val SAMPLE = "i"
    const val FORGET = "r"
}

/** One light's finished measurement, as it is kept with the visit. */
@Serializable
data class UrineReading(
    val lamp: Lamp,
    val nm: Int,
    val clear: Float,
    val sample: Float,
    /** Optical density: 0 lets all the light through, 1 a tenth of it. */
    val density: Float,
    val gain: Int = 0,
    val at: Long = 0,
) {
    /** The share of the light that came through, in percent. */
    val through: Float get() = 100 * 10f.pow(-density)
}

/**
 * The urine test of one visit: what the photometer measured, light by light.
 *
 * Kept as measured. Turning a density into "low" or "high" vitamin D needs the calibration of
 * the reagent that is used; until that is known the app says so and does not guess.
 */
@Serializable
data class UrineTest(val readings: List<UrineReading> = emptyList()) {
    fun of(lamp: Lamp) = readings.firstOrNull { it.lamp == lamp }
    fun with(reading: UrineReading) = UrineTest(readings.filter { it.lamp != reading.lamp } + reading)
}

/** How it stands with the device, for the button at the top and the page. */
sealed interface Link {
    /** Not connected. [problem] says what stood in the way last time, if anything. */
    data class Off(val problem: Problem? = null) : Link
    data object Searching : Link
    data class On(val state: DeviceState, /** The newest message for each lamp. */ val lamps: Map<Lamp, DeviceState> = emptyMap()) : Link

    enum class Problem {
        NO_PERMISSION, BLUETOOTH_OFF, LOCATION_OFF, NOT_FOUND, LOST, NOT_SUPPORTED;

        val said: String
            get() = when (this) {
                NO_PERMISSION -> tr("The app may not use Bluetooth yet. Allow it to find the device.")
                BLUETOOTH_OFF -> tr("Bluetooth is off. Turn it on to find the device.")
                LOCATION_OFF -> tr("On this phone, Location has to be on to find a device nearby. Your place is not recorded for this.")
                NOT_FOUND -> tr("The device was not found. Switch it on, bring it close, and check that no other phone is using it.")
                LOST -> tr("The connection was lost. Bring the device closer and connect again.")
                NOT_SUPPORTED -> tr("This phone has no Bluetooth that fits the device.")
            }
    }
}

/**
 * Follows the messages of the device and tells when a measurement asked for here is finished.
 *
 * The device remembers its last sample until it is told to forget, and that sample may have
 * been another child's. So only one that was asked for by this app counts as this child's.
 */
class Conversation {
    var link: Link.On? = null
        private set
    private var waitingFor: Lamp? = null

    fun asked(command: String) { if (command == DeviceCommand.SAMPLE) waitingFor = link?.state?.lamp else if (command != DeviceCommand.CLEAR_TUBE) waitingFor = null }

    /** @return the finished measurement, if this message brought one */
    fun heard(state: DeviceState, now: Long): UrineReading? {
        val lamps = link?.lamps.orEmpty().let { if (state.lamp == null) it else it + (state.lamp to state) }
        link = Link.On(state, lamps)
        if (state.busy) return null
        val lamp = waitingFor ?: return null
        if (state.lamp != lamp) return null
        waitingFor = null
        val clear = state.clear
        val sample = state.sample
        val density = state.density
        return if (clear == null || sample == null || density == null || state.error != DeviceError.NONE) null
        else UrineReading(lamp, state.nmOf(lamp), clear, sample, density, state.gain, now)
    }

    fun ended() { link = null; waitingFor = null }
}
