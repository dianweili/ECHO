package com.echo.network

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit

sealed class ChatEvent {
    data class Delta(val content: String) : ChatEvent()
    data class Error(val message: String) : ChatEvent()
    object Done : ChatEvent()
}

class EchoApiClient(private val urlProvider: () -> String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun streamChat(apiId: String, messages: List<Map<String, String>>): Flow<ChatEvent> =
        callbackFlow {
            val baseUrl = urlProvider()
            val body = buildJsonObject {
                put("api_id", apiId)
                putJsonArray("messages") {
                    messages.forEach { m ->
                        addJsonObject {
                            put("role", m["role"] ?: "user")
                            put("content", m["content"] ?: "")
                        }
                    }
                }
            }.toString()

            val request = Request.Builder()
                .url("$baseUrl/chat")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()

            val listener = object : EventSourceListener() {
                override fun onEvent(source: EventSource, id: String?, type: String?, data: String) {
                    try {
                        val json = Json.parseToJsonElement(data).jsonObject
                        when (json["type"]?.jsonPrimitive?.content) {
                            "delta" -> trySend(ChatEvent.Delta(json["content"]!!.jsonPrimitive.content))
                            "error" -> trySend(ChatEvent.Error(json["message"]!!.jsonPrimitive.content))
                            "done"  -> trySend(ChatEvent.Done)
                        }
                    } catch (_: Exception) {}
                }

                override fun onFailure(source: EventSource, t: Throwable?, response: Response?) {
                    val msg = t?.message ?: response?.message ?: "Unknown error"
                    trySend(ChatEvent.Error(msg))
                    close()
                }

                override fun onClosed(source: EventSource) { close() }
            }

            val source = EventSources.createFactory(client).newEventSource(request, listener)
            awaitClose { source.cancel() }
        }

    suspend fun fetchApis(): List<ApiInfo> {
        val baseUrl = urlProvider()
        val request = Request.Builder().url("$baseUrl/apis").get().build()
        val response = client.newCall(request).execute()
        val text = response.body?.string() ?: "[]"
        return Json.decodeFromString(text)
    }
}
