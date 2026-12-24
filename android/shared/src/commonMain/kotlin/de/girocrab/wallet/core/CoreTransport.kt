package de.girocrab.wallet.core

import kotlin.io.encoding.Base64
import kotlin.reflect.KClass
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.listSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * Carries JSON to the Rust `WalletBridge`. Implemented in Swift on iOS.
 * Errors come back inside the JSON, so nothing is thrown across the language boundary.
 */
interface CoreTransport {
    fun openVault(path: String, key: ByteArray): String
    fun call(request: String): String
    fun callAsync(request: String, onResult: (String) -> Unit)
    fun release(handle: Long)
}

@PublishedApi
internal val coreJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal class Arguments {
    val values = LinkedHashMap<String, JsonElement>()

    inline fun <reified T> arg(name: String, value: T) {
        values[name] = coreJson.encodeToJsonElement(value)
    }

    /** File contents travel as base64. */
    fun arg(name: String, value: ByteArray, @Suppress("UNUSED_PARAMETER") encoding: UnsignedBytesSerializer) {
        values[name] = JsonPrimitive(Base64.encode(value))
    }
}

private fun encode(handle: Long, method: String, build: Arguments.() -> Unit): String =
    JsonObject(
        mapOf(
            "handle" to JsonPrimitive(handle),
            "method" to JsonPrimitive(method),
            "args" to JsonObject(Arguments().apply(build).values),
        ),
    ).toString()

internal class Reply(private val text: String) {
    @PublishedApi
    internal fun value(): JsonElement {
        val reply = coreJson.parseToJsonElement(text).jsonObject
        reply["error"]?.let { throw coreException(it.jsonObject) }
        return reply["ok"] ?: JsonNull
    }

    inline fun <reified T> decode(): T = coreJson.decodeFromJsonElement(value())
}

internal fun CoreTransport.request(handle: Long, method: String, build: Arguments.() -> Unit): Reply =
    // Reading the value here makes calls without a result report their errors too.
    Reply(call(encode(handle, method, build))).also { it.value() }

internal suspend fun CoreTransport.requestAsync(handle: Long, method: String, build: Arguments.() -> Unit): Reply {
    val result = kotlinx.coroutines.CompletableDeferred<String>()
    callAsync(encode(handle, method, build)) { result.complete(it) }
    return Reply(result.await()).also { it.value() }
}

internal fun CoreTransport.openVaultHandle(path: String, key: ByteArray): Long = Reply(openVault(path, key)).decode()

private fun coreException(error: JsonObject): CoreException {
    val fields = error["fields"] as? JsonObject ?: JsonObject(emptyMap())
    fun text(name: String) = fields[name]?.jsonPrimitive?.content.orEmpty()
    return when (error["type"]?.jsonPrimitive?.content) {
        "Database" -> CoreException.Database(text("message"))
        "WrongKey" -> CoreException.WrongKey()
        "NotFound" -> CoreException.NotFound(text("what"))
        "InvalidInput" -> CoreException.InvalidInput(text("message"))
        "MissingSetting" -> CoreException.MissingSetting(text("key"))
        "Network" -> CoreException.Network(text("message"))
        "Bank" -> CoreException.Bank(text("code"), text("message"))
        "Authentication" -> CoreException.Authentication(text("message"))
        "Protocol" -> CoreException.Protocol(text("message"))
        "BrowserLoginRequired" -> CoreException.BrowserLoginRequired(text("message"))
        "SessionClosed" -> CoreException.SessionClosed()
        "BankingBlocked" -> CoreException.BankingBlocked(text("message"))
        "SchemaTooNew" -> CoreException.SchemaTooNew(
            fields.getValue("vault_version").jsonPrimitive.long,
            fields.getValue("app_version").jsonPrimitive.long,
        )
        else -> CoreException.Protocol("Unknown core error")
    }
}

/** Rust writes bytes as numbers from 0 to 255; Kotlin bytes are signed. */
object UnsignedBytesSerializer : KSerializer<ByteArray> {
    override val descriptor: SerialDescriptor =
        listSerialDescriptor(kotlinx.serialization.descriptors.PrimitiveSerialDescriptor("UnsignedByte", PrimitiveKind.INT))

    override fun serialize(encoder: Encoder, value: ByteArray) =
        (encoder as JsonEncoder).encodeJsonElement(
            kotlinx.serialization.json.JsonArray(value.map { JsonPrimitive(it.toInt() and 0xFF) }),
        )

    override fun deserialize(decoder: Decoder): ByteArray {
        val array = (decoder as JsonDecoder).decodeJsonElement() as kotlinx.serialization.json.JsonArray
        return ByteArray(array.size) { array[it].jsonPrimitive.content.toInt().toByte() }
    }
}

internal class Variant<T : Any>(
    val wire: String,
    val type: KClass<out T>,
    val serializer: KSerializer<out T>?,
    val instance: T?,
)

/** Serde's default enum format: `"Unit"` or `{"Name": {…}}`. */
internal abstract class ExternallyTaggedSerializer<T : Any>(name: String, private val variants: List<Variant<out T>>) : KSerializer<T> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor(name)

    override fun deserialize(decoder: Decoder): T {
        val json = (decoder as JsonDecoder)
        return when (val e = json.decodeJsonElement()) {
            is JsonPrimitive -> variants.firstOrNull { it.wire == e.content }?.instance
            is JsonObject -> variants.firstOrNull { it.wire in e }?.let { v ->
                v.serializer?.let { json.json.decodeFromJsonElement(it, e.getValue(v.wire)) }
            }
            else -> null
        } ?: throw SerializationException("Unknown ${descriptor.serialName}")
    }

    @Suppress("UNCHECKED_CAST")
    override fun serialize(encoder: Encoder, value: T) {
        val json = encoder as JsonEncoder
        val v = variants.first { it.type.isInstance(value) }
        json.encodeJsonElement(
            v.serializer?.let {
                JsonObject(mapOf(v.wire to json.json.encodeToJsonElement(it as KSerializer<T>, value)))
            } ?: JsonPrimitive(v.wire),
        )
    }
}
