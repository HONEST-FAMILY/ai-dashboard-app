package com.honestfamily.dashboard.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

class Mics(
    context: Context,
    heard: (Mic, ShortArray, Int) -> Unit,
    failed: (MicFail) -> Unit,
    broken: (LineFault) -> Unit,
    changed: () -> Unit,
) : MicHands {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val phoneEar = Ear("voice-ear", broken) { pcm, length -> heard(Mic.PHONE, pcm, length) }
    private val earphoneEar = Ear("voice-ear-2", null) { pcm, length -> heard(Mic.EARPHONE, pcm, length) }
    private var absentAt = 0L
    private var present = false

    val finder = EarphoneMic(context, changed)
    val switch = MicSwitch(this, failed)

    override val phone: MicLine get() = phoneEar
    override val earphone: MicLine get() = earphoneEar
    override val link: Link get() = finder.link

    val own: Set<Int> get() = phoneEar.sessions + earphoneEar.sessions

    val phoneBlocks: Long get() = phoneEar.blocks

    val earphoneBlocks: Long get() = earphoneEar.blocks

    val hollow: Long get() = phoneEar.hollow + earphoneEar.hollow

    val revived: Long get() = phoneEar.revived

    val silenced: Boolean
        get() = when {
            phoneEar.open -> phoneEar.silenced
            earphoneEar.open -> earphoneEar.silenced
            else -> false
        }

    fun mute(now: Long): Boolean = listOf(phoneEar, earphoneEar).filter { it.open }.let { open -> open.isNotEmpty() && open.all { it.mute(now) } }

    fun open(mic: Mic): Boolean = if (mic == Mic.EARPHONE) earphoneEar.open else phoneEar.open

    fun meet(here: Boolean, now: Long) {
        if (here && !present && now - absentAt >= AWAY_MS) switch.forgive()
        if (!here && present) absentAt = now
        present = here
    }

    override fun phoneOn() = phoneEar.open(builtin())

    override fun phoneOff() {
        phoneEar.close()
    }

    override fun earphoneOn() = earphoneEar.open(finder.input)

    override fun earphoneOff() {
        earphoneEar.close()
    }

    override fun askLink() = finder.ask()

    override fun dropLink() = finder.drop()

    fun close(): Boolean {
        val done = listOf(phoneEar.close(), earphoneEar.close())
        finder.close()
        return done.all { it }
    }

    private fun builtin(): AudioDeviceInfo? {
        val inputs = audio.getDevices(AudioManager.GET_DEVICES_INPUTS)
        if (inputs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }) return null
        val mics = inputs.filter { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
        return mics.firstOrNull { it.address == "bottom" } ?: mics.firstOrNull()
    }

    companion object {
        private const val AWAY_MS = 3_000L
    }
}
