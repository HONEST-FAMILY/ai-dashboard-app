package com.honestfamily.dashboard.wear.workout

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal fun JSONObject.text(key: String): String? =
    if (isNull(key)) null else optString(key).trim().ifEmpty { null }

internal fun JSONObject.number(key: String): Double? =
    if (isNull(key)) null else optDouble(key).takeIf { !it.isNaN() }

internal fun JSONObject.int(key: String): Int? = number(key)?.roundToInt()

internal fun JSONObject.long(key: String): Long? = when (val value = if (isNull(key)) null else opt(key)) {
    is Number -> value.toLong()
    is String -> value.toDoubleOrNull()?.roundToLong()
    else -> null
}

internal fun JSONObject.flag(key: String): Boolean = when (val value = if (isNull(key)) null else opt(key)) {
    is Boolean -> value
    is Number -> value.toInt() != 0
    is String -> value == "true" || value == "1"
    else -> false
}

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

internal fun JSONArray?.texts(): List<String> =
    if (this == null) emptyList()
    else (0 until length()).mapNotNull { if (isNull(it)) null else optString(it).trim().ifEmpty { null } }

internal fun parseObject(text: String?): JSONObject? =
    try {
        if (text.isNullOrBlank()) null else JSONObject(text)
    } catch (e: Exception) {
        null
    }
