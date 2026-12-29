package com.teamposhan.biomed.ui.dev

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/** Tells a phone that is shaken on purpose from one that is carried, put down or dropped. */
internal class ShakeCount {
    private val jolts = ArrayDeque<Long>()
    private var quietUntil = 0L

    /** @param g how hard the phone is moved, 1 at rest; @return whether this was the last of a shake */
    fun feel(g: Float, atMs: Long): Boolean {
        if (g < HARD || atMs < quietUntil) return false
        // One swing is felt many times in a row.
        if (jolts.isNotEmpty() && atMs - jolts.last() < SWING_MS) return false
        jolts.addLast(atMs)
        while (atMs - jolts.first() > WITHIN_MS) jolts.removeFirst()
        if (jolts.size < SWINGS) return false
        jolts.clear()
        quietUntil = atMs + 1_500
        return true
    }

    private companion object {
        const val HARD = 2.2f
        const val SWING_MS = 90L
        const val WITHIN_MS = 1_200L
        const val SWINGS = 4
    }
}

internal class Shake(context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val count = ShakeCount()

    fun start() {
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() { sensors?.unregisterListener(this) }

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        if (count.feel(sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH, event.timestamp / 1_000_000)) onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
