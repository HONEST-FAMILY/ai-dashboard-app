package com.honestfamily.dashboard.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchTalkTest {
    @Test
    fun versionIsReadOnlyForOurOwnApp() {
        assertEquals(100L, WatchTalk.versionIn("package:com.honestfamily.dashboard versionCode:100"))
        assertEquals(100L, WatchTalk.versionIn("package:com.honestfamily.dashboard.other versionCode:7\npackage:com.honestfamily.dashboard versionCode:100 \n"))
        assertNull(WatchTalk.versionIn("package:com.honestfamily.dashboard.other versionCode:7"))
        assertNull(WatchTalk.versionIn(""))
    }

    @Test
    fun answersBecomeTroubles() {
        assertNull(WatchTalk.troubleIn("Success"))
        assertNull(WatchTalk.troubleIn("some notice\nSuccess\n"))
        assertEquals(Trouble.NO_ROOM, WatchTalk.troubleIn("Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]"))
        assertEquals(Trouble.NO_ROOM, WatchTalk.troubleIn("Error: java.io.IOException: Requested internal only, but not enough space"))
        assertEquals(Trouble.NO_ROOM, WatchTalk.troubleIn("Error: failed to write; Failed to allocate 36000000 because only 1200 allocatable"))
        assertEquals(Trouble.OTHER_MAKER, WatchTalk.troubleIn("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package signatures do not match]"))
        assertEquals(Trouble.WATCH_TOO_OLD, WatchTalk.troubleIn("Failure [INSTALL_FAILED_OLDER_SDK: Requires newer sdk version #30]"))
        assertEquals(Trouble.BLOCKED, WatchTalk.troubleIn("Failure [INSTALL_FAILED_VERIFICATION_FAILURE: Install not allowed]"))
        assertEquals(Trouble.BAD_FILE, WatchTalk.troubleIn("Failure [INSTALL_PARSE_FAILED_NOT_APK]"))
        assertEquals(Trouble.UNKNOWN, WatchTalk.troubleIn(""))
    }
}
