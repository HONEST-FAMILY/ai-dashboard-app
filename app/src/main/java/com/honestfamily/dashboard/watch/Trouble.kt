package com.honestfamily.dashboard.watch

import java.io.IOException

enum class Trouble {
    PHONE_TOO_OLD,
    NO_WIFI,
    OTHER_WIFI,
    VPN_ON,
    WRONG_CODE,
    CODE_CLOSED,
    WRONG_ADDRESS,
    NO_ANSWER,
    NO_PORT,
    SWITCHED_OFF,
    FORGOTTEN,
    NOT_A_WATCH,
    NO_INTERNET,
    BAD_FILE,
    NO_ROOM,
    PHONE_NO_ROOM,
    WATCH_TOO_OLD,
    OTHER_MAKER,
    NEWER_THERE,
    BLOCKED,
    CUT_OFF,
    UNKNOWN
}

class TroubleException(val trouble: Trouble, detail: String? = null, cause: Throwable? = null) : IOException(detail ?: trouble.name, cause)
