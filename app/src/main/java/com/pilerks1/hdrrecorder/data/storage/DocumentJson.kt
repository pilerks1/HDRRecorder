package com.pilerks1.hdrrecorder.data.storage

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal fun JSONObject.putNullable(key: String, value: Any?) { put(key, value ?: JSONObject.NULL) }

/** Reads a value written by [putNullable]; a missing key is an error, not null. */
internal fun <T> JSONObject.nullable(key: String, read: JSONObject.(String) -> T): T? {
    if (!has(key)) throw JSONException("Missing $key")
    return if (isNull(key)) null else read(key)
}

internal fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
