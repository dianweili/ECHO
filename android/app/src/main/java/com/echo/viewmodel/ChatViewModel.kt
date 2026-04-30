package com.echo.viewmodel

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echo.data.model.Message
import com.echo.data.repository.ChatRepository
import com.echo.network.ChatEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChatUiState(
    val messages: List<Message> = emptyList(),
    val streamingContent: String = "",
    val isStreaming: Boolean = false,
    val webSearchEnabled: Boolean = false,
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val repo: ChatRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val sessionId: String = checkNotNull(savedState["sessionId"])
    private val apiId: String = checkNotNull(savedState["apiId"])

    private val _streaming = MutableStateFlow("")
    private val _isStreaming = MutableStateFlow(false)
    private val _webSearchEnabled = MutableStateFlow(false)

    val uiState: StateFlow<ChatUiState> = combine(
        repo.observeMessages(sessionId),
        _streaming,
        _isStreaming,
        _webSearchEnabled,
    ) { msgs, stream, busy, webSearch ->
        ChatUiState(
            messages = msgs,
            streamingContent = stream,
            isStreaming = busy,
            webSearchEnabled = webSearch,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChatUiState())

    fun toggleWebSearch() {
        _webSearchEnabled.value = !_webSearchEnabled.value
    }

    fun send(text: String) {
        if (_isStreaming.value) return
        Log.d("ChatViewModel", "send sessionId=$sessionId apiId=$apiId text=$text webSearch=${_webSearchEnabled.value}")
        viewModelScope.launch {
            _isStreaming.value = true
            _streaming.value = ""
            repo.sendMessage(sessionId, apiId, text, _webSearchEnabled.value).collect { event ->
                Log.d("ChatViewModel", "event=$event")
                when (event) {
                    is ChatEvent.Delta -> _streaming.value += event.content
                    is ChatEvent.Error -> _streaming.value += "\n[Error: ${event.message}]"
                    is ChatEvent.SearchResult -> Unit
                    is ChatEvent.Done  -> {}
                }
            }
            Log.d("ChatViewModel", "send complete")
            _streaming.value = ""
            _isStreaming.value = false
        }
    }
}
