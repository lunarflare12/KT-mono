package dev.dd.taskssidebar.provider.jira

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

internal fun parseJson(text: String): JsonElement = JsonParser.parseString(text)

internal fun JsonElement.asObj(): JsonObject = asJsonObject

internal fun JsonObject.str(key: String): String {
    val value = get(key) ?: return ""
    if (value.isJsonNull) {
        return ""
    }
    return if (value.isJsonPrimitive) value.asString else value.toString()
}

internal fun JsonObject.obj(key: String): JsonObject? {
    val value = get(key) ?: return null
    return if (value.isJsonObject) value.asJsonObject else null
}

internal fun JsonObject.arr(key: String): JsonArray {
    val value = get(key) ?: return JsonArray()
    return if (value.isJsonArray) value.asJsonArray else JsonArray()
}
