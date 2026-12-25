package com.honestfamily.dashboard.act

import org.json.JSONObject

internal fun JSONObject.text(name: String): String = if (isNull(name)) "" else optString(name).trim()
