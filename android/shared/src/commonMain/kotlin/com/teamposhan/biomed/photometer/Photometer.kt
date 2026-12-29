package com.teamposhan.biomed.photometer

import com.teamposhan.biomed.text.tr
import kotlin.math.pow
import kotlinx.serialization.Serializable

/** The two lights of the photometer. The device tells the wavelengths itself; these are what it is built with. */
enum class Lamp(val channel: Int, val nm: Int) {
    GREEN(1, 515), YELLOW(2, 590);

    val select get() = channel.toString()
}

/** What can go wrong, as the device numbers it. */
enum class DeviceError(val code: Int) {
    NONE(0), SENSOR(1), SATURATED(2), NEED_CLEAR(3), NO_LIGHT(4), TOO_DARK(5), NO_LAMP(6), OTHER(-1);

    val said: String
        get() = when (this) {
            NONE -> ""
            SENSOR -> tr("The device cannot find its light sensor. It tries again by itself every two seconds; if this stays, check its wires.")
            SATURATED -> tr("Too much light gets in. Close the lid fully, away from sun and lamps, and try again.")
            NEED_CLEAR -> tr("Calibrate with the clear tube first.")
            NO_LIGHT -> tr("Almost no light comes through the clear tube. Is it clean, straight and filled with clear liquid?")
            TOO_DARK -> tr("The sample lets almost no light through. Check that the tube is in straight, or thin the sample as your laboratory says.")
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

    /**
     * The device has its first code, which looks at the green light through the yellow part of its
     * sensor and the other way round. Its numbers cannot be put right here: they were measured there.
     */
    val outdated: Boolean get() = Lamp.entries.any { nmOf(it) != it.nm }

    companion object {
        const val SIZE = 20

        /** A trembling sensor can put a clear tube a hair under nought. More than that stays visible: something is wrong. */
        fun settled(density: Float) = if (density < 0 && density > -0.01f) 0f else density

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
                gain = u8(3), clear = f32(4), sample = f32(8), density = f32(12)?.let(::settled), nm = listOf(u16(16), u16(18)),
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
    data class On(
        val state: DeviceState,
        /** The newest message for each lamp. */
        val lamps: Map<Lamp, DeviceState> = emptyMap(),
        /** What the device is being led through; null while it rests. */
        val work: Work? = null,
        val trouble: Trouble? = null,
        val calibrations: Map<Lamp, Calibration> = emptyMap(),
        val calibrated: Boolean = false,
        val live: Live? = null,
        /** What was measured by touch, lamp by lamp. */
        val touched: Map<Lamp, LivePoint> = emptyMap(),
    ) : Link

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
