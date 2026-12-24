package de.girocrab.wallet.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

// The part of Android's org.json the app uses, with the same lenient reading.

class JSONObject internal constructor(private val values: MutableMap<String, JsonElement>) {
    constructor() : this(LinkedHashMap())
    constructor(json: String) : this((Json.parseToJsonElement(json) as? JsonObject ?: error("Not a JSON object")).toMutableMap())

    internal val element: JsonElement get() = JsonObject(values)

    fun put(name: String, value: String) { values[name] = JsonPrimitive(value) }
    fun put(name: String, value: Boolean) { values[name] = JsonPrimitive(value) }
    fun put(name: String, value: Number) { values[name] = JsonPrimitive(value) }

    fun has(name: String): Boolean = name in values
    fun isNull(name: String): Boolean = values[name].let { it == null || it is JsonNull }

    private fun primitive(name: String): JsonPrimitive? = values[name] as? JsonPrimitive

    fun optString(name: String, fallback: String = ""): String = values[name]?.let {
        if (it is JsonPrimitive) it.content else it.toString()
    } ?: fallback
    fun optDouble(name: String, fallback: Double = Double.NaN): Double = primitive(name)?.content?.toDoubleOrNull() ?: fallback
    fun optLong(name: String, fallback: Long = 0L): Long =
        primitive(name)?.content?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() } ?: fallback
    fun optBoolean(name: String, fallback: Boolean = false): Boolean =
        primitive(name)?.content?.lowercase()?.toBooleanStrictOrNull() ?: fallback
    fun optJSONArray(name: String): JSONArray? = (values[name] as? JsonArray)?.let { JSONArray(it.toMutableList()) }
    fun optJSONObject(name: String): JSONObject? = (values[name] as? JsonObject)?.let { JSONObject(it.toMutableMap()) }

    fun getJSONObject(name: String): JSONObject = optJSONObject(name) ?: error("No object for $name")
    fun getJSONArray(name: String): JSONArray = optJSONArray(name) ?: error("No array for $name")
    fun getDouble(name: String): Double = primitive(name)?.content?.toDoubleOrNull() ?: error("No number for $name")
    fun getLong(name: String): Long = getDouble(name).let { primitive(name)!!.content.toLongOrNull() ?: it.toLong() }

    override fun toString(): String = element.toString()
}

class JSONArray internal constructor(private val values: MutableList<JsonElement>) {
    constructor() : this(mutableListOf())
    constructor(json: String) : this((Json.parseToJsonElement(json) as? JsonArray ?: error("Not a JSON array")).toMutableList())

    fun put(value: JSONObject): JSONArray { values.add(value.element); return this }
    fun length(): Int = values.size
    fun getJSONObject(index: Int): JSONObject =
        (values.getOrNull(index) as? JsonObject)?.let { JSONObject(it.toMutableMap()) } ?: error("No object at $index")
    fun optJSONObject(index: Int): JSONObject? = (values.getOrNull(index) as? JsonObject)?.let { JSONObject(it.toMutableMap()) }
    fun optJSONArray(index: Int): JSONArray? = (values.getOrNull(index) as? JsonArray)?.let { JSONArray(it.toMutableList()) }
    fun isNull(index: Int): Boolean = values.getOrNull(index).let { it == null || it is JsonNull }
    fun optLong(index: Int, fallback: Long = 0L): Long =
        (values.getOrNull(index) as? JsonPrimitive)?.content?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() } ?: fallback
    fun getDouble(index: Int): Double = (values.getOrNull(index) as? JsonPrimitive)?.doubleOrNull ?: error("No number at $index")
    fun optDouble(index: Int, fallback: Double = Double.NaN): Double = (values.getOrNull(index) as? JsonPrimitive)?.doubleOrNull ?: fallback

    override fun toString(): String = JsonArray(values).toString()
}
