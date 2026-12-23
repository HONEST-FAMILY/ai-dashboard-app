package com.honestfamily.dashboard.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.annotation.RequiresApi
import java.util.concurrent.atomic.AtomicInteger

class EarphoneMic(private val context: Context, private val changed: () -> Unit = {}) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val turn = AtomicInteger()
    private var thread: HandlerThread? = null
    private var worker: Handler? = null
    private var watching: Any? = null
    private var held = false
    private var wantedId = 0

    @Volatile
    private var readyAt = 0L

    @Volatile
    var link = Link.NONE
        private set

    @Volatile
    var input: AudioDeviceInfo? = null
        private set

    fun connected(): AudioDeviceInfo? =
        if (Build.VERSION.SDK_INT < 31) null else candidates().firstOrNull { VoicePrefs.isEarphone(context, nameOf(it)) }

    fun unknown(): String? =
        if (Build.VERSION.SDK_INT < 31) null else candidates().map { nameOf(it) }.firstOrNull { !VoicePrefs.isEarphone(context, it) }

    @Synchronized
    fun ask() {
        input = null
        if (Build.VERSION.SDK_INT < 31) {
            link = Link.REFUSED
            return
        }
        val mine = turn.incrementAndGet()
        link = Link.ASKING
        hand().post { take(mine) }
    }

    @Synchronized
    fun drop() {
        turn.incrementAndGet()
        link = Link.NONE
        input = null
        if (Build.VERSION.SDK_INT >= 31) worker?.post { letGo() }
    }

    @Synchronized
    fun close() {
        drop()
        thread?.quitSafely()
        thread = null
        worker = null
    }

    fun linkDropped() {
        if (link != Link.READY || SystemClock.elapsedRealtime() - readyAt < SETTLE_MS) return
        link = Link.NONE
        changed()
    }

    private fun hand(): Handler = worker ?: HandlerThread("voice-link").let {
        it.start()
        thread = it
        Handler(it.looper).also { made -> worker = made }
    }

    @RequiresApi(31)
    private fun take(mine: Int) {
        if (mine != turn.get()) return
        val target = connected()
        if (target == null) {
            end(mine, Link.REFUSED)
            return
        }
        wantedId = target.id
        watch()
        held = true
        val taken = try {
            audio.setCommunicationDevice(target)
        } catch (e: Exception) {
            false
        }
        if (mine != turn.get()) return
        if (!taken) {
            letGo()
            end(mine, Link.REFUSED)
            return
        }
        look(mine, target, SystemClock.elapsedRealtime())
    }

    @RequiresApi(31)
    private fun look(mine: Int, target: AudioDeviceInfo, askedAt: Long) {
        if (mine != turn.get() || link != Link.ASKING) return
        if (audio.communicationDevice?.id == target.id || SystemClock.elapsedRealtime() - askedAt >= TRY_ANYWAY_MS) {
            ready(mine, target)
        } else {
            worker?.postDelayed({ look(mine, target, askedAt) }, LOOK_MS)
        }
    }

    private fun ready(mine: Int, target: AudioDeviceInfo) {
        val from = inputOf(target)
        input = from
        readyAt = SystemClock.elapsedRealtime()
        end(mine, if (from == null) Link.REFUSED else Link.READY)
    }

    @Synchronized
    private fun end(mine: Int, result: Link) {
        if (mine != turn.get()) return
        link = result
        changed()
    }

    @RequiresApi(31)
    private fun watch() {
        if (watching != null) return
        val listener = AudioManager.OnCommunicationDeviceChangedListener {
            if (link == Link.READY && it?.id != wantedId) linkDropped()
        }
        audio.addOnCommunicationDeviceChangedListener({ worker?.post(it) }, listener)
        watching = listener
    }

    @RequiresApi(31)
    private fun letGo() {
        (watching as? AudioManager.OnCommunicationDeviceChangedListener)?.let { audio.removeOnCommunicationDeviceChangedListener(it) }
        watching = null
        if (!held) return
        held = false
        audio.clearCommunicationDevice()
    }

    @RequiresApi(31)
    private fun candidates(): List<AudioDeviceInfo> = try {
        audio.availableCommunicationDevices.filter {
            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }.sortedBy { if (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) 0 else 1 }
    } catch (e: Exception) {
        emptyList()
    }

    private fun inputOf(target: AudioDeviceInfo): AudioDeviceInfo? {
        val inputs = audio.getDevices(AudioManager.GET_DEVICES_INPUTS).filter { it.type == target.type }
        return inputs.firstOrNull { it.address == target.address } ?: inputs.firstOrNull()
    }

    companion object {
        private const val LOOK_MS = 150L
        private const val TRY_ANYWAY_MS = 3_000L
        private const val SETTLE_MS = 1_500L

        fun nameOf(device: AudioDeviceInfo): String = device.productName?.toString()?.trim().orEmpty()
    }
}
