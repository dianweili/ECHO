package com.echo.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echo.data.model.Session
import com.echo.data.repository.ChatRepository
import com.echo.network.ApiInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SessionsViewModel @Inject constructor(
    private val repo: ChatRepository,
) : ViewModel() {

    val sessions: StateFlow<List<Session>> = repo.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _apis = MutableStateFlow<List<ApiInfo>>(emptyList())
    val apis: StateFlow<List<ApiInfo>> = _apis.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching { _apis.value = repo.fetchApis() }
        }
    }

    fun createSession(name: String, apiId: String, onCreated: (Session) -> Unit) {
        viewModelScope.launch {
            val session = repo.createSession(name, apiId)
            onCreated(session)
        }
    }

    fun deleteSession(session: Session) {
        viewModelScope.launch { repo.deleteSession(session) }
    }
}
