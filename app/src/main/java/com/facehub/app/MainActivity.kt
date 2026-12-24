package com.facehub.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.gotrue.gotrue
import io.github.jan.supabase.gotrue.providers.builtin.Email
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private enum class Tab(val label: String) { Feed("Feed"), Channels("Channels"), Messages("Messages"), Menu("Menu") }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FacehubApp() }
    }
}

@Composable
private fun FacehubApp() {
    var signedIn by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (FacehubBackend.isConfigured) {
            signedIn = runCatching {
                withContext(Dispatchers.IO) {
                    FacehubBackend.client.gotrue.currentSessionOrNull() != null
                }
            }.getOrDefault(false)
        }
        checking = false
    }
    MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF3157D5))) {
        when {
            checking -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            !FacehubBackend.isConfigured -> CenterMessage("Supabase is not configured. Add SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY to local.properties, then rebuild.")
            !signedIn -> AuthScreen { signedIn = true }
            else -> MainSocialApp { signedIn = false }
        }
    }
}

@Composable
private fun CenterMessage(message: String) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Facehub", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(message)
    }
}

@Composable
private fun AuthScreen(onAuthenticated: () -> Unit) {
    val scope = rememberCoroutineScope()
    var createAccount by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Facehub", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(if (createAccount) "Create your account" else "Welcome back", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(20.dp))
        if (createAccount) {
            OutlinedTextField(name, { name = it }, label = { Text("Display name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(10.dp))
        }
        OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(password, { password = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(12.dp))
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(8.dp)) }
        Button(
            enabled = !busy && email.isNotBlank() && password.length >= 6 && (!createAccount || name.isNotBlank()),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true
                message = null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            if (createAccount) {
                                FacehubBackend.client.gotrue.signUpWith(Email) {
                                    this.email = email.trim()
                                    this.password = password
                                    data = buildJsonObject { put("display_name", name.trim()) }
                                }
                            } else {
                                FacehubBackend.client.gotrue.loginWith(Email) {
                                    this.email = email.trim()
                                    this.password = password
                                }
                            }
                        }
                        val active = withContext(Dispatchers.IO) {
                            FacehubBackend.client.gotrue.currentSessionOrNull() != null
                        }
                        if (active) onAuthenticated()
                        else message = "Check your email for the confirmation link, then sign in."
                    } catch (e: Exception) {
                        message = e.message ?: "Authentication failed. Please try again."
                    } finally { busy = false }
                }
            }
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Text(if (createAccount) "Create account" else "Sign in")
        }
        TextButton(onClick = { createAccount = !createAccount; message = null }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(if (createAccount) "Already have an account? Sign in" else "New to Facehub? Create account")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainSocialApp(onLogout: () -> Unit) {
    var selected by remember { mutableStateOf(Tab.Feed) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Facehub", fontWeight = FontWeight.Bold) }) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    val icon = when (tab) {
                        Tab.Feed -> Icons.Default.Home
                        Tab.Channels -> Icons.Default.Campaign
                        Tab.Messages -> Icons.Default.Chat
                        Tab.Menu -> Icons.Default.Menu
                    }
                    NavigationBarItem(selected == tab, { selected = tab }, { Icon(icon, tab.label) }, label = { Text(tab.label) })
                }
            }
        }
    ) { padding ->
        when (selected) {
            Tab.Feed -> FeedScreen(Modifier.padding(padding))
            Tab.Channels -> ChannelsScreen(Modifier.padding(padding))
            Tab.Messages -> MessagesScreen(Modifier.padding(padding))
            Tab.Menu -> MenuScreen(Modifier.padding(padding), onLogout)
        }
    }
}

@Composable
private fun FeedScreen(modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Your feed", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        items(listOf("Welcome to Facehub! Share what's happening.", "Your community starts here. Follow channels and connect with people.")) { post ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Facehub", fontWeight = FontWeight.Bold); Text(post)
                    Row { TextButton(onClick = {}) { Icon(Icons.Default.FavoriteBorder, null); Text(" Like") }; TextButton(onClick = {}) { Icon(Icons.Default.ChatBubbleOutline, null); Text(" Comment") } }
                }
            }
        }
    }
}

@Composable
private fun ChannelsScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Channels", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Telegram-style public channels", color = MaterialTheme.colorScheme.onSurfaceVariant)
        listOf("Facehub Updates", "Technology Talk", "Community Hub").forEach { name ->
            ListItem(headlineContent = { Text(name) }, supportingContent = { Text("Tap to view channel posts") }, leadingContent = { Icon(Icons.Default.Campaign, null) }, trailingContent = { TextButton(onClick = {}) { Text("Join") } })
            HorizontalDivider()
        }
    }
}

@Composable
private fun MessagesScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Messages", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp)); Text("Your conversations will appear here.")
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {}) { Icon(Icons.Default.Call, null); Text(" Voice call") }
            OutlinedButton(onClick = {}) { Icon(Icons.Default.Videocam, null); Text(" Video call") }
        }
        Text("Calling is not connected to an RTC provider yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MenuScreen(modifier: Modifier = Modifier, onLogout: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Menu", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        ListItem(headlineContent = { Text("Profile") }, leadingContent = { Icon(Icons.Default.Person, null) })
        ListItem(headlineContent = { Text("Settings") }, leadingContent = { Icon(Icons.Default.Settings, null) })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        HorizontalDivider()
        Button(
            enabled = !busy, modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { FacehubBackend.client.gotrue.logout() }
                        onLogout()
                    } catch (e: Exception) { error = e.message ?: "Could not sign out." }
                    finally { busy = false }
                }
            }
        ) { Icon(Icons.Default.Logout, null); Spacer(Modifier.width(8.dp)); Text(if (busy) "Signing out..." else "Log out") }
    }
}
