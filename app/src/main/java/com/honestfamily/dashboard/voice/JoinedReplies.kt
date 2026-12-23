package com.honestfamily.dashboard.voice

class JoinedReplies {
    private var sound = VoicedSound()
    private var by = Mic.OFF
    private var to = 0L
    private var count = 0

    fun add(change: Long, reply: VoicedSound, mic: Mic): VoicedSound? {
        if (change != to || mic != by) forget()
        to = change
        by = mic
        count++
        sound.join(reply)
        return sound.takeIf { count > 1 }
    }

    fun forget() {
        sound = VoicedSound()
        by = Mic.OFF
        to = 0
        count = 0
    }
}
