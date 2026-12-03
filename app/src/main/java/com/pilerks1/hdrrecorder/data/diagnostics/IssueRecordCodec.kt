package com.pilerks1.hdrrecorder.data.diagnostics

import org.json.JSONObject

internal object IssueRecordCodec {
    fun encode(issue: IssueRecord) = JSONObject().apply {
        put("id", issue.id); put("code", issue.code.name); put("time", issue.timestamp)
        put("operation", issue.operation); put("details", issue.details); put("count", issue.occurrences)
        put("settings", JSONObject(issue.settings))
    }

    fun decode(json: JSONObject): IssueRecord? {
        val code = IssueCode.entries.firstOrNull { it.name == json.getString("code") } ?: return null
        return IssueRecord(
            json.getString("id"), code, json.getLong("time"),
            json.getString("operation").take(100), json.getString("details"), json.optInt("count", 1).coerceAtLeast(1),
            json.optJSONObject("settings")?.let { settings ->
                ISSUE_SETTINGS_KEYS.filter { settings.has(it) }.associateWith { settings.getString(it) }
            }.orEmpty()
        )
    }
}
