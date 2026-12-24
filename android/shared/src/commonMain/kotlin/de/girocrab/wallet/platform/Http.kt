package de.girocrab.wallet.platform

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.encodeURLQueryComponent

class HttpReply(val status: Int, val body: String, val retryAfter: String?) {
    val isOk: Boolean get() = status in 200..299
}

/** For the few public requests outside the Rust core (quotes, exchange rates, Wallet import). */
object Http {
    private val client by lazy {
        HttpClient {
            expectSuccess = false
            install(HttpTimeout)
        }
    }

    suspend fun get(url: String, headers: Map<String, String>, connectMs: Long, readMs: Long): HttpReply =
        send(HttpMethod.Get, url, headers, null, connectMs, readMs)

    suspend fun postJson(url: String, json: String, headers: Map<String, String>, connectMs: Long, readMs: Long): HttpReply =
        send(HttpMethod.Post, url, headers + (HttpHeaders.ContentType to "application/json"), json, connectMs, readMs)

    private suspend fun send(
        method: HttpMethod, url: String, headers: Map<String, String>, body: String?, connectMs: Long, readMs: Long,
    ): HttpReply {
        val response = client.request(url) {
            this.method = method
            for ((name, value) in headers) header(name, value)
            if (body != null) setBody(body)
            timeout {
                connectTimeoutMillis = connectMs
                socketTimeoutMillis = readMs
            }
        }
        return HttpReply(response.status.value, response.bodyAsText(), response.headers[HttpHeaders.RetryAfter])
    }
}

/** Like Java's `URLEncoder.encode(text, "UTF-8")`. */
fun urlEncode(text: String): String = text.encodeURLQueryComponent(encodeFull = true, spaceToPlus = true)
