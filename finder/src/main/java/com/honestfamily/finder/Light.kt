package com.honestfamily.finder

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper

class Light(context: Context) {
    private val cameras = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val handler = Handler(Looper.getMainLooper())
    private var lamp: String? = null
    private var on = false

    fun start() {
        lamp = lamp ?: find()
        if (lamp != null) blink()
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        if (on) turn(false)
    }

    private fun blink() {
        turn(!on)
        handler.postDelayed(::blink, if (on) SHINE_MS else REST_MS)
    }

    private fun turn(to: Boolean) {
        on = to
        try {
            lamp?.let { cameras.setTorchMode(it, to) }
        } catch (e: Exception) {
        }
    }

    private fun find(): String? = try {
        cameras.cameraIdList.firstOrNull {
            val about = cameras.getCameraCharacteristics(it)
            about.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                about.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val SHINE_MS = 180L
        const val REST_MS = 320L
    }
}
