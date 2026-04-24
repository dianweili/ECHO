package com.echo.viewmodel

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

    val uiState: StateFlow<ChatUiState> = combine(
        repo.observeMessages(sessionId),
        _streaming,
        _isStreaming,
    ) { msgs, stream, busy ->
        ChatUiState(messages = msgs, streamingContent = stream, isStreaming = busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChatUiState())

    fun send(text: String) {
        if (_isStreaming.value) return
        viewModelScope.launch {
            _isStreaming.value = true
            _streaming.value = ""
            repo.sendMessage(sessionId, apiId, text).collect { event ->
                when (event) {
                    is ChatEvent.Delta -> _streaming.value += event.content
                    is ChatEvent.Error -> _streaming.value += "\n[Error: ${event.message}]"
                    is ChatEvent.Done  -> {}
                }
            }
            _streaming.value = ""
            _isStreaming.value = false
        }
    }
}
