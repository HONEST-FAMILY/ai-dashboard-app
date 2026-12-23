package com.honestfamily.dashboard.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

class Outlets(private val context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun of(sound: AudioAttributes): List<AudioDeviceInfo> = try {
        if (Build.VERSION.SDK_INT >= 33) {
            audio.getAudioDevicesForAttributes(sound)
        } else {
            val outs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
            outs.filter { it.type in OUTSIDE }.ifEmpty { outs.filter { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun onlyMine(sound: AudioAttributes): Boolean {
        val outs = of(sound)
        return outs.isNotEmpty() && outs.all { onEar(it) }
    }

    fun onEar(device: AudioDeviceInfo): Boolean = when (device.type) {
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_HEARING_AID -> true
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET -> VoicePrefs.isEarphone(context, EarphoneMic.nameOf(device))
        else -> false
    }

    fun volume(stream: Int): Float = try {
        audio.getStreamVolume(stream).toFloat() / audio.getStreamMaxVolume(stream)
    } catch (e: Exception) {
        1f
    }

    companion object {
        private val OUTSIDE = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
        )
    }
}
