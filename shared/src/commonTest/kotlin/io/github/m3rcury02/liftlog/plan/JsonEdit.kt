package io.github.m3rcury02.liftlog.plan

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Test helper: edit JSON as plain maps and lists. */
object JsonEdit {
    fun toMutable(e: JsonElement): Any? =
        when (e) {
            is JsonObject -> e.entries.associateTo(LinkedHashMap()) { it.key to toMutable(it.value) }
            is JsonArray -> e.mapTo(ArrayList()) { toMutable(it) }
            JsonNull -> null
            is JsonPrimitive -> e
        }

    fun toJson(a: Any?): JsonElement =
        when (a) {
            null -> JsonNull
            is JsonElement -> a
            is Map<*, *> -> JsonObject(a.entries.associate { it.key as String to toJson(it.value) })
            is List<*> -> JsonArray(a.map { toJson(it) })
            is String -> JsonPrimitive(a)
            is Number -> JsonPrimitive(a)
            is Boolean -> JsonPrimitive(a)
            else -> error("Unsupported ${a::class}")
        }

    fun edit(json: String, block: (MutableMap<String, Any?>) -> Unit): String {
        val m = toMutable(Json.parseToJsonElement(json)).o()
        block(m)
        return toJson(m).toString()
    }
}

@Suppress("UNCHECKED_CAST")
fun Any?.o(): MutableMap<String, Any?> = this as MutableMap<String, Any?>

@Suppress("UNCHECKED_CAST")
fun Any?.l(): MutableList<Any?> = this as MutableList<Any?>

fun MutableMap<String, Any?>.obj(key: String) = this[key].o()

fun MutableMap<String, Any?>.list(key: String) = this[key].l()

fun MutableMap<String, Any?>.lift(day: Int, block: Int, lift: Int) =
    list("days")[day].o().list("blocks")[block].o().list("lifts")[lift].o()
