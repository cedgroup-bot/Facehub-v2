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

private enum class Tab(val label: String) { Feed("Feed"), Channels("Channels"), Messages("Messages"), Menu("Menu") }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FacehubApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FacehubApp() {
    var selected by remember { mutableStateOf(Tab.Feed) }
    var signedOut by remember { mutableStateOf(false) }
    MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF3157D5))) {
        if (signedOut) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("You are signed out")
                    Button(onClick = { signedOut = false }) { Text("Return to Facehub") }
                }
            }
        } else {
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
                            NavigationBarItem(
                                selected = selected == tab,
                                onClick = { selected = tab },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            ) { padding ->
                when (selected) {
                    Tab.Feed -> FeedScreen(Modifier.padding(padding))
                    Tab.Channels -> ChannelsScreen(Modifier.padding(padding))
                    Tab.Messages -> MessagesScreen(Modifier.padding(padding))
                    Tab.Menu -> MenuScreen(Modifier.padding(padding), onLogout = { signedOut = true })
                }
            }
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
                    Text("Facehub", fontWeight = FontWeight.Bold)
                    Text(post)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {}) { Icon(Icons.Default.FavoriteBorder, null); Text(" Like") }
                        TextButton(onClick = {}) { Icon(Icons.Default.ChatBubbleOutline, null); Text(" Comment") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelsScreen(modifier: Modifier = Modifier) {
    val channels = listOf("Facehub Updates", "Technology Talk", "Community Hub")
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Channels", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Telegram-style public channels", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        channels.forEach { name ->
            ListItem(
                headlineContent = { Text(name) },
                supportingContent = { Text("Tap to view channel posts") },
                leadingContent = { Icon(Icons.Default.Campaign, null) },
                trailingContent = { TextButton(onClick = {}) { Text("Join") } }
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun MessagesScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Messages", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("Your conversations will appear here when messaging is connected.")
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {}) { Icon(Icons.Default.Call, null); Text(" Voice call") }
            OutlinedButton(onClick = {}) { Icon(Icons.Default.Videocam, null); Text(" Video call") }
        }
        Spacer(Modifier.height(8.dp))
        Text("Calling buttons are visual placeholders until an RTC service is configured.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MenuScreen(modifier: Modifier = Modifier, onLogout: () -> Unit) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Menu", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        ListItem(headlineContent = { Text("Profile") }, leadingContent = { Icon(Icons.Default.Person, null) })
        ListItem(headlineContent = { Text("Settings") }, leadingContent = { Icon(Icons.Default.Settings, null) })
        HorizontalDivider()
        Button(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Logout, null)
            Spacer(Modifier.width(8.dp))
            Text("Log out")
        }
    }
}
