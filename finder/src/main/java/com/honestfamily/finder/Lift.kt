package com.honestfamily.finder

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

class Lift(context: Context, private val changed: (Boolean) -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var tilt = Tilt()

    fun start() {
        tilt = Tilt()
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        if (tilt.feel(event.values[0], event.values[1], event.values[2], event.timestamp / 1_000_000)) changed(tilt.held)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
