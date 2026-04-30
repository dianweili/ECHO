package com.echo.ui.sessions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.echo.data.model.Session
import com.echo.viewmodel.SessionsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
    onOpenSession: (Session) -> Unit,
    onSettings: () -> Unit,
    vm: SessionsViewModel = hiltViewModel(),
) {
    val sessions by vm.sessions.collectAsState()
    val apis by vm.apis.collectAsState()
    val apiError by vm.apiError.collectAsState()
    var showNewDialog by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshApis()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ECHO") },
                actions = {
                    TextButton(onClick = onSettings) { Text("设置") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showNewDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "新建会话")
            }
        }
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            if (apiError != null) {
                item {
                    Text(
                        text = "获取 API 列表失败：$apiError",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            items(sessions, key = { it.id }) { session ->
                ListItem(
                    headlineContent = { Text(session.name) },
                    supportingContent = { Text(session.apiId, style = MaterialTheme.typography.bodySmall) },
                    trailingContent = {
                        IconButton(onClick = { vm.deleteSession(session) }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除")
                        }
                    },
                    modifier = Modifier.clickable { onOpenSession(session) }
                )
                HorizontalDivider()
            }
        }
    }

    if (showNewDialog) {
        NewSessionDialog(
            apis = apis,
            onDismiss = { showNewDialog = false },
            onCreate = { name, apiId ->
                vm.createSession(name, apiId) { session ->
                    showNewDialog = false
                    onOpenSession(session)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewSessionDialog(
    apis: List<com.echo.network.ApiInfo>,
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var selectedApi by remember { mutableStateOf(apis.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建会话") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("会话名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = selectedApi?.name ?: "选择 API",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("使用的 API") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        apis.forEach { api ->
                            DropdownMenuItem(
                                text = { Text("${api.name} (${api.provider})") },
                                onClick = { selectedApi = api; expanded = false }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank() && selectedApi != null) onCreate(name, selectedApi!!.id) },
                enabled = name.isNotBlank() && selectedApi != null,
            ) { Text("创建") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
