package com.echo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.echo.ui.chat.ChatScreen
import com.echo.ui.sessions.SessionsScreen
import com.echo.ui.settings.SettingsScreen
import com.echo.ui.theme.EchoTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { EchoTheme { EchoNavGraph() } }
    }
}

@Composable
fun EchoNavGraph() {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "sessions") {
        composable("sessions") {
            SessionsScreen(
                onOpenSession = { session ->
                    nav.navigate("chat/${session.id}/${session.name}/${session.apiId}")
                },
                onSettings = { nav.navigate("settings") }
            )
        }
        composable(
            "chat/{sessionId}/{sessionName}/{apiId}",
            arguments = listOf(
                navArgument("sessionId") { type = NavType.StringType },
                navArgument("sessionName") { type = NavType.StringType },
                navArgument("apiId") { type = NavType.StringType },
            )
        ) { back ->
            val name = back.arguments?.getString("sessionName") ?: ""
            ChatScreen(sessionName = name, onBack = { nav.popBackStack() })
        }
        composable("settings") {
            SettingsScreen(onBack = { nav.popBackStack() })
        }
    }
}
