package com.echo.ui.chat

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import com.echo.data.model.Message
import com.echo.viewmodel.ChatViewModel
import io.noties.markwon.Markwon
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.latex.JLatexMathPlugin
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    sessionName: String,
    onBack: () -> Unit,
    vm: ChatViewModel = hiltViewModel(),
) {
    val uiState by vm.uiState.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.messages.size, uiState.streamingContent) {
        listState.scrollToItem(0)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(sessionName) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .imePadding()
                .navigationBarsPadding(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (uiState.streamingContent.isNotEmpty()) {
                    item(key = "streaming") {
                        StreamingBubble(uiState.streamingContent)
                    }
                }
                items(uiState.messages.reversed(), key = { it.id }) { msg ->
                    MessageBubble(msg)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 联网搜索开关
                IconButton(onClick = { vm.toggleWebSearch() }) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = "联网搜索",
                        tint = if (uiState.webSearchEnabled)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("输入消息…") },
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val text = input.trim()
                        if (text.isNotEmpty() && !uiState.isStreaming) {
                            vm.send(text)
                            input = ""
                        }
                    },
                    enabled = input.isNotBlank() && !uiState.isStreaming,
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: Message) {
    val isUser = msg.role == "user"
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        val containerColor = when {
            msg.isError -> MaterialTheme.colorScheme.errorContainer
            isUser -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceVariant
        }
        val textColor = when {
            msg.isError -> MaterialTheme.colorScheme.onErrorContainer
            isUser -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp, topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp,
                    )
                )
                .background(containerColor)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            MarkdownText(
                markdown = msg.content,
                textColor = textColor.toArgb(),
                onCopy = {
                    clipboard.setText(AnnotatedString(msg.content))
                    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
private fun StreamingBubble(content: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        val textColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
        Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            MarkdownText(content + "▌", textColor)
        }
    }
}

@Composable
private fun MarkdownText(markdown: String, textColor: Int, onCopy: (() -> Unit)? = null) {
    val context = LocalContext.current
    val markwon = remember {
        Markwon.builder(context)
            .usePlugin(MarkwonInlineParserPlugin.create())
            .usePlugin(TablePlugin.create(context))
            .usePlugin(
                JLatexMathPlugin.create(
                    JLatexMathPlugin.builder(48f)
                        .inlinesEnabled(true)
                        .blocksEnabled(true)
                        .errorHandler { latex, error ->
                            Log.e("ChatScreen", "latex render error: latex=$latex", error)
                            null
                        }
                        .build()
                )
            )
            .build()
    }
    AndroidView(
        factory = { ctx ->
            android.widget.TextView(ctx).apply {
                setTextColor(textColor)
                textSize = 16f
                setLineSpacing(0f, 1.25f)
                if (onCopy != null) {
                    setOnLongClickListener {
                        onCopy()
                        true
                    }
                }
            }
        },
        update = { tv ->
            tv.setTextColor(textColor)
            if (onCopy != null) {
                tv.setOnLongClickListener {
                    onCopy()
                    true
                }
            }
            try {
                val processed = preprocessMarkdownForLatex(markdown)
                Log.d(
                    "ChatScreen",
                    "md_render has_block=${markdown.contains("\$\$")} has_bracket_inline=${markdown.contains("\\(")} has_dollar_inline=${processed.contains("$") && !processed.contains("\$\$")} len=${markdown.length}"
                )
                markwon.setMarkdown(tv, processed)
            } catch (e: Exception) {
                Log.e("ChatScreen", "Markdown render failed", e)
                tv.text = markdown
            }
        }
    )
}

private val CE_REGEX = Regex("""\\ce\{([^{}]+)\}""")
private val INLINE_BRACKET_LATEX_REGEX = Regex("""\\\((.+?)\\\)""", setOf(RegexOption.DOT_MATCHES_ALL))
private val BLOCK_BRACKET_LATEX_REGEX = Regex("""\\\[(.+?)\\\]""", setOf(RegexOption.DOT_MATCHES_ALL))

private fun preprocessMarkdownForLatex(input: String): String {
    var output = input

    output = CE_REGEX.replace(output) { match ->
        val expr = match.groupValues[1]
        "$$${mhchemToLatex(expr)}$$"
    }

    output = INLINE_BRACKET_LATEX_REGEX.replace(output) { match ->
        "\n\n$$${match.groupValues[1].trim()}$$\n\n"
    }

    output = BLOCK_BRACKET_LATEX_REGEX.replace(output) { match ->
        "$$${match.groupValues[1].trim()}$$"
    }

    if (input != output) {
        Log.d("ChatScreen", "latex preprocessed: before=${input.take(160)} after=${output.take(160)}")
    }
    return output
}

private fun mhchemToLatex(expr: String): String {
    var s = expr.trim()
    s = s.replace("<=>", " \\leftrightarrow ")
        .replace("->", " \\rightarrow ")
        .replace("<-", " \\leftarrow ")
    s = Regex("""([A-Za-z\)])(\d+)""").replace(s) { m ->
        "${m.groupValues[1]}_{${m.groupValues[2]}}"
    }
    s = Regex("""\^(\d*[+-])""").replace(s) { m ->
        "^{${m.groupValues[1]}}"
    }
    return s
}
