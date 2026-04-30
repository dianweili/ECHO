package com.echo.data.repository

import com.echo.data.db.MessageDao
import com.echo.data.db.SessionDao
import com.echo.data.model.Message
import com.echo.data.model.Session
import com.echo.network.ApiInfo
import com.echo.network.ChatEvent
import com.echo.network.EchoApiClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val CONTEXT_TOKEN_THRESHOLD = 32768
private const val APPROX_CHARS_PER_TOKEN = 4

@Singleton
class ChatRepository @Inject constructor(
    private val sessionDao: SessionDao,
    private val messageDao: MessageDao,
    private val apiClient: EchoApiClient,
) {
    fun observeSessions(): Flow<List<Session>> = sessionDao.observeAll()

    fun observeMessages(sessionId: String): Flow<List<Message>> =
        messageDao.observeBySession(sessionId)

    suspend fun createSession(name: String, apiId: String): Session {
        val session = Session(id = UUID.randomUUID().toString(), name = name, apiId = apiId)
        sessionDao.upsert(session)
        return session
    }

    suspend fun deleteSession(session: Session) {
        sessionDao.delete(session)
    }

    suspend fun fetchApis(): List<ApiInfo> = apiClient.fetchApis()

    fun sendMessage(sessionId: String, apiId: String, userText: String, webSearch: Boolean): Flow<ChatEvent> = flow {
        val userMsg = Message(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            role = "user",
            content = userText,
        )
        messageDao.upsert(userMsg)
        sessionDao.touch(sessionId)

        val history = messageDao.getBySession(sessionId)
        val compressed = compressIfNeeded(sessionId, apiId, history)

        val payload = compressed.filter { !it.isError }.map {
            mapOf("role" to it.role, "content" to it.content)
        }

        val assistantId = UUID.randomUUID().toString()
        val sb = StringBuilder()
        var isError = false

        apiClient.streamChat(apiId, payload, webSearch).collect { event ->
            emit(event)
            when (event) {
                is ChatEvent.Delta -> sb.append(event.content)
                is ChatEvent.Error -> { sb.append(event.message); isError = true }
                is ChatEvent.SearchResult -> Unit
                is ChatEvent.Done  -> {}
            }
        }

        if (sb.isNotEmpty()) {
            messageDao.upsert(
                Message(
                    id = assistantId,
                    sessionId = sessionId,
                    role = "assistant",
                    content = sb.toString(),
                    isError = isError,
                )
            )
        }
    }

    // Summarize oldest messages when total estimated tokens exceed threshold
    private suspend fun compressIfNeeded(
        sessionId: String,
        apiId: String,
        messages: List<Message>,
    ): List<Message> {
        val totalChars = messages.sumOf { it.content.length }
        if (totalChars / APPROX_CHARS_PER_TOKEN < CONTEXT_TOKEN_THRESHOLD) return messages

        // Keep the last 6 messages as-is; summarize everything before
        val keepCount = 6
        if (messages.size <= keepCount) return messages

        val toSummarize = messages.dropLast(keepCount)
        val toKeep = messages.takeLast(keepCount)

        val summaryPrompt = buildString {
            append("Please summarize the following conversation history concisely:\n\n")
            toSummarize.forEach { append("${it.role}: ${it.content}\n") }
        }

        val sb = StringBuilder()
        apiClient.streamChat(apiId, listOf(mapOf("role" to "user", "content" to summaryPrompt)), false)
            .collect { if (it is ChatEvent.Delta) sb.append(it.content) }

        val summaryText = sb.toString().ifBlank { return messages }

        // Replace old messages with a single summary system message
        messageDao.deleteByIds(toSummarize.map { it.id })
        val summaryMsg = Message(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            role = "system",
            content = "[Summary of earlier conversation]: $summaryText",
            createdAt = toSummarize.first().createdAt,
        )
        messageDao.upsert(summaryMsg)

        return listOf(summaryMsg) + toKeep
    }
}
