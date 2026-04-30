package com.echo.network

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.withContext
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
    data class SearchResult(val content: String) : ChatEvent()
    object Done : ChatEvent()
}

class EchoApiClient(private val urlProvider: () -> String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun streamChat(apiId: String, messages: List<Map<String, String>>, webSearch: Boolean): Flow<ChatEvent> =
        callbackFlow {
            val baseUrl = urlProvider()
            val body = buildJsonObject {
                put("api_id", apiId)
                put("web_search", webSearch)
                putJsonArray("messages") {
                    messages.forEach { m ->
                        addJsonObject {
                            put("role", m["role"] ?: "user")
                            put("content", m["content"] ?: "")
                        }
                    }
                }
            }.toString()

            Log.d("EchoApiClient", "streamChat url=$baseUrl/chat apiId=$apiId body=$body")

            val request = Request.Builder()
                .url("$baseUrl/chat")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()

            val listener = object : EventSourceListener() {
                override fun onEvent(source: EventSource, id: String?, type: String?, data: String) {
                    Log.d("EchoApiClient", "onEvent data=$data")
                    try {
                        val json = Json.parseToJsonElement(data).jsonObject
                        when (json["type"]?.jsonPrimitive?.content) {
                            "delta" -> trySend(ChatEvent.Delta(json["content"]!!.jsonPrimitive.content))
                            "error" -> trySend(ChatEvent.Error(json["message"]!!.jsonPrimitive.content))
                            "search_result" -> trySend(ChatEvent.SearchResult(json["content"]!!.jsonPrimitive.content))
                            "done"  -> trySend(ChatEvent.Done)
                        }
                    } catch (e: Exception) {
                        Log.e("EchoApiClient", "onEvent parse error", e)
                    }
                }

                override fun onFailure(source: EventSource, t: Throwable?, response: Response?) {
                    val msg = t?.message ?: response?.message ?: "Unknown error"
                    Log.e("EchoApiClient", "onFailure msg=$msg code=${response?.code}", t)
                    trySend(ChatEvent.Error(msg))
                    close()
                }

                override fun onOpen(source: EventSource, response: Response) {
                    Log.d("EchoApiClient", "onOpen code=${response.code}")
                }

                override fun onClosed(source: EventSource) {
                    Log.d("EchoApiClient", "onClosed")
                    close()
                }
            }

            val source = EventSources.createFactory(client).newEventSource(request, listener)
            awaitClose { source.cancel() }
        }

    suspend fun fetchApis(): List<ApiInfo> = withContext(Dispatchers.IO) {
        val baseUrl = urlProvider()
        Log.d("EchoApiClient", "fetchApis url=$baseUrl/apis")
        try {
            val request = Request.Builder().url("$baseUrl/apis").get().build()
            val response = client.newCall(request).execute()
            val text = response.body?.string() ?: "[]"
            Log.d("EchoApiClient", "fetchApis response code=${response.code} body=$text")
            Json.decodeFromString(text)
        } catch (e: Exception) {
            Log.e("EchoApiClient", "fetchApis failed", e)
            throw e
        }
    }
}
