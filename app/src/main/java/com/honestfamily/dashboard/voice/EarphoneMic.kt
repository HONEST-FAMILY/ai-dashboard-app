package com.honestfamily.dashboard.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class EarphoneMic(private val context: Context, private val lost: () -> Unit = {}) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var watching: Any? = null

    @Volatile
    private var heldId = 0

    @Volatile
    private var heldAt = 0L

    @Volatile
    var held = false
        private set

    fun connected(): AudioDeviceInfo? =
        if (Build.VERSION.SDK_INT < 31) null else candidates().firstOrNull { VoicePrefs.isEarphone(context, nameOf(it)) }

    fun unknown(): String? =
        if (Build.VERSION.SDK_INT < 31) null else candidates().map { nameOf(it) }.firstOrNull { !VoicePrefs.isEarphone(context, it) }

    fun take(): AudioDeviceInfo? = if (Build.VERSION.SDK_INT < 31) null else takeNow()

    fun release() {
        if (!held || Build.VERSION.SDK_INT < 31) return
        held = false
        (watching as? AudioManager.OnCommunicationDeviceChangedListener)?.let { audio.removeOnCommunicationDeviceChangedListener(it) }
        watching = null
        audio.clearCommunicationDevice()
    }

    fun linkDropped() {
        if (held && SystemClock.elapsedRealtime() - heldAt > SETTLE_MS) lost()
    }

    @RequiresApi(31)
    private fun takeNow(): AudioDeviceInfo? {
        val target = connected() ?: return null
        if (held && audio.communicationDevice?.id == target.id) return input(target)
        val ready = CountDownLatch(1)
        val listener = AudioManager.OnCommunicationDeviceChangedListener { if (it?.id == target.id) ready.countDown() }
        audio.addOnCommunicationDeviceChangedListener({ it.run() }, listener)
        val taken = try {
            audio.setCommunicationDevice(target) &&
                (audio.communicationDevice?.id == target.id || ready.await(WAIT_MS, TimeUnit.MILLISECONDS))
        } catch (e: Exception) {
            false
        } finally {
            audio.removeOnCommunicationDeviceChangedListener(listener)
        }
        held = true
        val from = if (taken) input(target) else null
        if (from == null) release() else watch(target)
        return from
    }

    @RequiresApi(31)
    private fun watch(target: AudioDeviceInfo) {
        heldId = target.id
        heldAt = SystemClock.elapsedRealtime()
        if (watching != null) return
        val listener = AudioManager.OnCommunicationDeviceChangedListener { if (held && it?.id != heldId) lost() }
        audio.addOnCommunicationDeviceChangedListener({ it.run() }, listener)
        watching = listener
    }

    @RequiresApi(31)
    private fun candidates(): List<AudioDeviceInfo> = try {
        audio.availableCommunicationDevices.filter {
            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }.sortedBy { if (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) 0 else 1 }
    } catch (e: Exception) {
        emptyList()
    }

    private fun input(target: AudioDeviceInfo): AudioDeviceInfo? {
        val inputs = audio.getDevices(AudioManager.GET_DEVICES_INPUTS).filter { it.type == target.type }
        return inputs.firstOrNull { it.address == target.address } ?: inputs.firstOrNull()
    }

    companion object {
        private const val WAIT_MS = 3_000L
        private const val SETTLE_MS = 2_500L

        fun nameOf(device: AudioDeviceInfo): String = device.productName?.toString()?.trim().orEmpty()
    }
}
