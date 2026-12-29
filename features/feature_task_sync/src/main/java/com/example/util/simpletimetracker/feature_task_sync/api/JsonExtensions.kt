package com.example.util.simpletimetracker.feature_task_sync.api

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive

fun JsonObject.obj(name: String): JsonObject? = get(name) as? JsonObject

fun JsonObject.array(name: String): List<JsonObject> {
    return (get(name) as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
}

fun JsonObject.string(name: String): String? {
    return (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.asString
}

fun JsonObject.number(name: String): Double? {
    return (get(name) as? JsonPrimitive)?.takeIf { it.isNumber }?.asDouble
}

fun JsonObject.boolean(name: String): Boolean {
    return (get(name) as? JsonPrimitive)?.takeIf { it.isBoolean }?.asBoolean ?: false
}

fun json(vararg values: Pair<String, Any?>): JsonObject {
    return JsonObject().apply { values.forEach { (key, value) -> add(key, toJson(value)) } }
}

private fun toJson(value: Any?): JsonElement {
    return when (value) {
        null -> JsonNull.INSTANCE
        is JsonElement -> value
        is String -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is List<*> -> JsonArray().apply { value.forEach { add(toJson(it)) } }
        else -> error("Not supported $value")
    }
}
