package com.facehub.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
                    FacehubBackend.client.auth.awaitInitialization()
                    FacehubBackend.client.auth.currentSessionOrNull() != null
                }
            }.getOrDefault(false)
        }
        checking = false
    }
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF294FE8), onPrimary = Color.White,
            secondary = Color(0xFF718BEE), background = Color(0xFFF1F4FF),
            surface = Color(0xFFFEFEFF), surfaceVariant = Color(0xFFE6EBFF),
            onSurface = Color(0xFF121A33), onSurfaceVariant = Color(0xFF68738F),
            primaryContainer = Color(0xFFE5EAFE), onPrimaryContainer = Color(0xFF1E347F)
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(26.dp),
            extraLarge = RoundedCornerShape(32.dp)
        )
    ) {
        when {
            checking -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            !FacehubBackend.isConfigured -> CenterMessage("Supabase is not configured. Add SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY to local.properties, then rebuild.")
            !signedIn -> FacehubAuthScreen { signedIn = true }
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
        OutlinedTextField(
            password, { password = it }, label = { Text("Password") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = PasswordVisualTransformation()
        )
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
                                FacehubBackend.client.auth.signUpWith(Email) {
                                    this.email = email.trim()
                                    this.password = password
                                    data = buildJsonObject { put("display_name", name.trim()) }
                                }
                            } else {
                                FacehubBackend.client.auth.signInWith(Email) {
                                    this.email = email.trim()
                                    this.password = password
                                }
                            }
                        }
                        val active = withContext(Dispatchers.IO) {
                            FacehubBackend.client.auth.currentSessionOrNull() != null
                        }
                        if (active) onAuthenticated()
                        else message = "Check your email for the confirmation link, then sign in."
                    } catch (e: Exception) {
                        message = FacehubErrors.message(e, "Authentication failed. Please try again.")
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
    var viewedProfileId by remember { mutableStateOf<String?>(null) }
    val myUserId = FacehubBackend.client.auth.currentUserOrNull()?.id.orEmpty()
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.Hub, contentDescription = null, tint = Color.White, modifier = Modifier.padding(8.dp).size(20.dp))
                        }
                        Column {
                            Text("Facehub", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                            Text("Connect. Share. Belong.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFFFDFEFF), tonalElevation = 8.dp, windowInsets = WindowInsets.navigationBars, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Tab.entries.forEach { tab ->
                    val icon = when (tab) {
                        Tab.Feed -> Icons.Default.Home
                        Tab.Channels -> Icons.Default.Campaign
                        Tab.Messages -> Icons.Default.Chat
                        Tab.Menu -> Icons.Default.Menu
                    }
                    NavigationBarItem(selected == tab, { selected = tab }, { Icon(icon, tab.label) }, label = { Text(tab.label, fontWeight = if (selected == tab) FontWeight.Bold else FontWeight.Medium) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Color.White, indicatorColor = MaterialTheme.colorScheme.primary, selectedTextColor = MaterialTheme.colorScheme.primary, unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant, unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant))
                }
            }
        }
    ) { padding ->
        when {
            viewedProfileId != null -> ProfileScreen(
                profileId = viewedProfileId!!,
                onBack = { viewedProfileId = null },
                onOpenProfile = { viewedProfileId = it }
            )
            selected == Tab.Feed -> FeedScreen(Modifier.padding(padding), onOpenProfile = { viewedProfileId = it })
            selected == Tab.Channels -> ChannelsScreen(Modifier.padding(padding))
            selected == Tab.Messages -> MessagesScreen(Modifier.padding(padding), onOpenProfile = { viewedProfileId = it })
            else -> MenuScreen(Modifier.padding(padding), onLogout, onOpenProfile = { viewedProfileId = it })
        }
    }
}

@Composable
private fun FeedScreen(modifier: Modifier = Modifier, onOpenProfile: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var posts by remember { mutableStateOf<List<PostDto>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            loading = true
            try {
                posts = withContext(Dispatchers.IO) { SocialRepository.loadFeed() }
                error = null
            } catch (e: Exception) {
                error = FacehubErrors.message(e, "Could not load the feed.")
            } finally { loading = false }
        }
    }
    LaunchedEffect(Unit) { reload() }

    Column(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF0F4FF), Color(0xFFFAFBFF), Color(0xFFF2F5FF)))).padding(horizontal = 20.dp, vertical = 18.dp)) {
        Text("Good to see you", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text("Here’s what’s happening in your community.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        Text("Your feed", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), elevation = CardDefaults.elevatedCardElevation(defaultElevation = 7.dp)) {
        Column(Modifier.padding(14.dp)) {
        OutlinedTextField(
            value = draft, onValueChange = { draft = it },
            label = { Text("What's happening?") },
            modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4
        )
        Button(
            enabled = !busy && draft.isNotBlank(),
            modifier = Modifier.align(Alignment.End),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { SocialRepository.createPost(draft) }
                        draft = ""
                        reload()
                    } catch (e: Exception) { error = FacehubErrors.message(e, "Could not publish post.") }
                    finally { busy = false }
                }
            }
        ) { Text(if (busy) "Publishing..." else "Share post") }
        }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (loading) CircularProgressIndicator(Modifier.padding(12.dp))
        if (!loading && posts.isEmpty()) Text("No posts yet. Be the first to share something!")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(posts, key = { it.id }) { post ->
                ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProfileLink(post.authorId, onOpenProfile)
                        Text(post.body)
                        Text(post.createdAt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelsScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var channels by remember { mutableStateOf<List<ChannelDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var joining by remember { mutableStateOf<String?>(null) }
    var channelName by remember { mutableStateOf("") }
    var channelDescription by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            loading = true
            try {
                channels = withContext(Dispatchers.IO) { SocialRepository.loadChannels() }
                error = null
            } catch (e: Exception) { error = FacehubErrors.message(e, "Could not load channels.") }
            finally { loading = false }
        }
    }
    LaunchedEffect(Unit) { reload() }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Text("Explore communities", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text("Find your people and join the conversation.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text("Channels", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Discover public community channels", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text("Create a channel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = channelName, onValueChange = { channelName = it },
            label = { Text("Channel name") }, modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedTextField(
            value = channelDescription, onValueChange = { channelDescription = it },
            label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth(), maxLines = 2
        )
        Button(
            enabled = !creating && channelName.isNotBlank(),
            onClick = {
                creating = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { SocialRepository.createChannel(channelName, channelDescription) }
                        channelName = ""
                        channelDescription = ""
                        reload()
                        error = "Your public channel has been created."
                    } catch (e: Exception) {
                        error = FacehubErrors.message(e, "Could not create channel.")
                    } finally { creating = false }
                }
            }
        ) { Text(if (creating) "Creating..." else "Create public channel") }
        Spacer(Modifier.height(8.dp))
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (loading) CircularProgressIndicator(Modifier.padding(12.dp))
        if (!loading && channels.isEmpty()) Text("No public channels yet. Create the first one above.")
        LazyColumn {
            items(channels, key = { it.id }) { channel ->
                ListItem(
                    headlineContent = { Text(channel.name, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text(channel.description.ifBlank { "Public channel" }) },
                    leadingContent = { Icon(Icons.Default.Campaign, null) },
                    trailingContent = {
                        TextButton(
                            enabled = joining == null,
                            onClick = {
                                joining = channel.id
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) { SocialRepository.joinChannel(channel.id) }
                                        error = "Joined ${channel.name}"
                                    } catch (e: Exception) {
                                        error = FacehubErrors.message(e, "Could not join channel.")
                                    } finally { joining = null }
                                }
                            }
                        ) { Text(if (joining == channel.id) "Joining..." else "Join") }
                    }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun MessagesScreen(modifier: Modifier = Modifier, onOpenProfile: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val messageListState = rememberLazyListState()
    var messages by remember { mutableStateOf<List<MessageDto>>(emptyList()) }
    var conversations by remember { mutableStateOf<List<ConversationDto>>(emptyList()) }
    var conversationId by remember { mutableStateOf("") }
    var recipientUsername by remember { mutableStateOf("") }
    var foundProfile by remember { mutableStateOf<ProfileDto?>(null) }
    var draft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var loadingOlder by remember { mutableStateOf(false) }
    var hasOlderMessages by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Merge newest-page refreshes without discarding older loaded history.
    fun mergeMessages(incoming: List<MessageDto>) {
        messages = (messages + incoming)
            .distinctBy { it.id }
            .sortedWith(compareBy<MessageDto> { it.createdAt }.thenBy { it.id })
    }

    fun reload() {
        // Capture the selection before launching IO so a fast conversation
        // switch cannot apply an older response to the newly selected chat.
        val requestedConversation = conversationId
        scope.launch {
            loading = true
            try {
                val latest = withContext(Dispatchers.IO) {
                    SocialRepository.loadMessages(
                        requestedConversation,
                        pageSize = SocialRepository.MESSAGE_PAGE_SIZE + 1
                    )
                }
                if (conversationId == requestedConversation) {
                    // Fetch one lookahead row so the UI knows whether another page exists.
                    mergeMessages(latest.takeLast(SocialRepository.MESSAGE_PAGE_SIZE))
                    hasOlderMessages = latest.size > SocialRepository.MESSAGE_PAGE_SIZE
                    error = null
                }
            } catch (e: Exception) {
                if (conversationId == requestedConversation) {
                    error = FacehubErrors.message(e, "Could not load messages.")
                }
            } finally {
                if (conversationId == requestedConversation) loading = false
            }
        }
    }
    LaunchedEffect(Unit) {
        reload()
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { SocialRepository.loadConversations() } }
                .onSuccess { conversations = it }
                .onFailure { error = FacehubErrors.message(it, "Could not load conversations.") }
        }
    }

    // Subscribe only to INSERT events for the selected conversation. Keep a
    // slower database refresh as a recovery path if a websocket drops events.
    LaunchedEffect(conversationId) {
        if (conversationId.isBlank()) return@LaunchedEffect
        val selectedConversation = conversationId
        val channel = FacehubBackend.client.channel("messages-$selectedConversation")
        val changes = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "messages"
        }
        val fallback = launch {
            while (true) {
                delay(30_000)
                runCatching {
                    withContext(Dispatchers.IO) {
                        SocialRepository.loadMessages(
                            selectedConversation,
                            pageSize = SocialRepository.MESSAGE_PAGE_SIZE + 1
                        )
                    }
                }.onSuccess {
                    if (conversationId == selectedConversation) {
                        mergeMessages(it.takeLast(SocialRepository.MESSAGE_PAGE_SIZE))
                        hasOlderMessages = it.size > SocialRepository.MESSAGE_PAGE_SIZE
                        error = null
                    }
                }.onFailure {
                    if (conversationId == selectedConversation) {
                        error = FacehubErrors.message(it, "Connection interrupted. Facehub will retry automatically.")
                    }
                }
            }
        }
        try {
            channel.subscribe()
            changes.collect { action ->
                // The current Kotlin Realtime API does not support the filter
                // configuration used by this app. Ignore inserts from other chats
                // before issuing any PostgREST request.
                val eventConversationId = action.record["conversation_id"]?.toString()?.trim('"')
                if (eventConversationId == selectedConversation &&
                    conversationId == selectedConversation
                ) {
                    // Coalesce rapid inserts into one newest-page refresh.
                    delay(150)
                    val latest = withContext(Dispatchers.IO) {
                        SocialRepository.loadMessages(
                            selectedConversation,
                            pageSize = SocialRepository.MESSAGE_PAGE_SIZE + 1
                        )
                    }
                    if (conversationId == selectedConversation) {
                        mergeMessages(latest.takeLast(SocialRepository.MESSAGE_PAGE_SIZE))
                        hasOlderMessages = latest.size > SocialRepository.MESSAGE_PAGE_SIZE
                        error = null
                    }
                }
            }
        } catch (e: Exception) {
            if (conversationId == selectedConversation) {
                error = FacehubErrors.message(e, "Live updates disconnected. Facehub will keep checking for messages.")
            }
        } finally {
            fallback.cancel()
            runCatching { channel.unsubscribe() }
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Text("Your conversations", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text("Stay close to the people who matter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Messages", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Private conversations", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(
                enabled = !loading && conversationId.isNotBlank(),
                onClick = { reload() }
            ) { Icon(Icons.Default.Refresh, contentDescription = null); Text("Refresh") }
        }
        Spacer(Modifier.height(8.dp))
        Text("Start a direct conversation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = recipientUsername, onValueChange = { recipientUsername = it; foundProfile = null },
            label = { Text("Find someone by @username") },
            supportingText = { Text("Usernames are 3–24 letters, numbers, or underscores.") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedButton(
            enabled = !busy && recipientUsername.isNotBlank(),
            onClick = {
                busy = true
                foundProfile = null
                scope.launch {
                    try {
                        foundProfile = withContext(Dispatchers.IO) {
                            SocialRepository.findProfileByUsername(recipientUsername)
                        }
                        if (foundProfile == null) error = "No Facehub account found with that username."
                        else error = null
                    } catch (e: Exception) {
                        error = FacehubErrors.message(e, "Could not search for that username.")
                    } finally { busy = false }
                }
            }
        ) { Text(if (busy) "Searching..." else "Find user") }
        foundProfile?.let { profile ->
            ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)) {
                ListItem(
                    headlineContent = { Text(profile.displayName, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("@${profile.username ?: "no_username"}") },
                    leadingContent = { Icon(Icons.Default.AccountCircle, null) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onOpenProfile(profile.id) }) { Text("Profile") }
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        conversationId = withContext(Dispatchers.IO) {
                                            SocialRepository.createDirectConversation(profile.id)
                                        }
                                        conversations = withContext(Dispatchers.IO) { SocialRepository.loadConversations() }
                                        reload()
                                        error = "Chat with ${profile.displayName} is ready."
                                        foundProfile = null
                                        recipientUsername = ""
                                    } catch (e: Exception) {
                                        error = FacehubErrors.message(e, "Could not create conversation.")
                                    } finally { busy = false }
                                }
                            }
                        ) { Text("Message") }
                        }
                    }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Your conversations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                scope.launch {
                    runCatching { withContext(Dispatchers.IO) { SocialRepository.loadConversations() } }
                        .onSuccess { conversations = it }
                        .onFailure { error = FacehubErrors.message(it, "Could not refresh conversations.") }
                }
            }) { Text("Refresh") }
        }
        if (conversations.isEmpty()) {
            Text("No conversations yet. Find a member by username above to start your first chat.")
        } else {
            LazyColumn(Modifier.heightIn(max = 150.dp)) {
                items(conversations, key = { it.id }) { conversation ->
                    TextButton(
                        onClick = {
                            conversationId = conversation.id
                            messages = emptyList()
                            loadingOlder = false
                            hasOlderMessages = false
                            loading = true
                            error = null
                            scope.launch {
                                try {
                                    val selectedMessages = withContext(Dispatchers.IO) {
                                        SocialRepository.loadMessages(conversation.id)
                                    }
                                    if (conversationId == conversation.id) {
                                        messages = selectedMessages
                                        hasOlderMessages = selectedMessages.size == SocialRepository.MESSAGE_PAGE_SIZE
                                    }
                                } catch (e: Exception) {
                                    if (conversationId == conversation.id) {
                                        error = FacehubErrors.message(e, "Could not load this conversation.")
                                    }
                                } finally {
                                    if (conversationId == conversation.id) loading = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = if (conversationId == conversation.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                conversation.title ?: "Direct chat · ${conversation.id.take(8)}",
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                color = if (conversationId == conversation.id) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (conversationId == conversation.id) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
        if (conversationId.isNotBlank()) {
            Text("Active conversation", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text("Choose a conversation above to start messaging.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft, onValueChange = { draft = it },
                placeholder = { Text("Write a message...") },
                modifier = Modifier.weight(1f), maxLines = 3, shape = RoundedCornerShape(22.dp),
                enabled = !busy
            )
            IconButton(
                enabled = !busy && conversationId.isNotBlank() && draft.isNotBlank(),
                onClick = {
                    val conversationToSendTo = conversationId
                    val messageToSend = draft.trim()
                    if (messageToSend.isBlank()) return@IconButton
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                SocialRepository.sendMessage(conversationToSendTo, messageToSend)
                            }
                            // A user may switch chats while the send request is in flight.
                            // Never clear the new chat's draft or surface an old-chat error there.
                            if (conversationId == conversationToSendTo && draft.trim() == messageToSend) {
                                draft = ""
                            }
                            val latest = withContext(Dispatchers.IO) {
                                SocialRepository.loadMessages(conversationToSendTo)
                            }
                            if (conversationId == conversationToSendTo) {
                                mergeMessages(latest)
                                hasOlderMessages = hasOlderMessages || latest.size == SocialRepository.MESSAGE_PAGE_SIZE
                            }
                        } catch (e: Exception) {
                            if (conversationId == conversationToSendTo) {
                                error = FacehubErrors.message(e, "Could not send message. Check that you belong to this conversation.")
                            }
                        }
                        finally { busy = false }
                    }
                }
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Send, contentDescription = "Send message", tint = if (conversationId.isNotBlank() && draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (loading) CircularProgressIndicator(Modifier.padding(12.dp))
        if (!loading && messages.isEmpty()) Text("No messages yet. Messages appear here when you're a member of a conversation.")
        val myUserId = FacehubBackend.client.auth.currentUserOrNull()?.id.orEmpty()
        if (hasOlderMessages && conversationId.isNotBlank()) {
            TextButton(
                enabled = !loadingOlder && !loading,
                onClick = {
                    val requestedConversation = conversationId
                    val cursorMessage = messages.firstOrNull()
                    val previousIndex = messageListState.firstVisibleItemIndex
                    val previousOffset = messageListState.firstVisibleItemScrollOffset
                    loadingOlder = true
                    scope.launch {
                        try {
                            if (cursorMessage == null || cursorMessage.createdAt.isBlank()) {
                                if (conversationId == requestedConversation) hasOlderMessages = false
                                return@launch
                            }
                            val older = withContext(Dispatchers.IO) {
                                SocialRepository.loadMessages(
                                    requestedConversation,
                                    beforeCreatedAt = cursorMessage.createdAt,
                                    beforeMessageId = cursorMessage.id,
                                    pageSize = SocialRepository.MESSAGE_PAGE_SIZE + 1
                                )
                            }
                            if (conversationId == requestedConversation) {
                                // loadMessages returns chronological order. Keep the 50 messages nearest
                                // the current cursor; discard only the extra oldest lookahead row.
                                val olderPage = older.takeLast(SocialRepository.MESSAGE_PAGE_SIZE)
                                val merged = (olderPage + messages).distinctBy { it.id }
                                    .sortedWith(compareBy<MessageDto> { it.createdAt }.thenBy { it.id })
                                messages = merged
                                hasOlderMessages = older.size > SocialRepository.MESSAGE_PAGE_SIZE
                                if (olderPage.isNotEmpty()) {
                                    messageListState.scrollToItem(previousIndex + olderPage.size, previousOffset)
                                }
                            }
                        } catch (e: Exception) {
                            if (conversationId == requestedConversation) {
                                error = FacehubErrors.message(e, "Could not load older messages.")
                            }
                        } finally {
                            if (conversationId == requestedConversation) loadingOlder = false
                        }
                    }
                }
            ) {
                if (loadingOlder) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text("Load older messages")
            }
        }
        LazyColumn(state = messageListState, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(messages, key = { it.id }) { message ->
                val mine = message.senderId == myUserId
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    Surface(
                        color = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        contentColor = if (mine) Color.White else MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(
                            topStart = 18.dp, topEnd = 18.dp,
                            bottomEnd = if (mine) 5.dp else 18.dp,
                            bottomStart = if (mine) 18.dp else 5.dp
                        ),
                        shadowElevation = 5.dp
                    ) {
                        Column(Modifier.widthIn(max = 300.dp).padding(horizontal = 14.dp, vertical = 10.dp)) {
                            if (!mine) ProfileLink(message.senderId, onOpenProfile)
                            Text(message.body, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {}) { Icon(Icons.Default.Call, null); Text(" Voice call") }
            OutlinedButton(onClick = {}) { Icon(Icons.Default.Videocam, null); Text(" Video call") }
        }
        Text("Voice/video calling still needs an RTC provider.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfileLink(profileId: String, onOpenProfile: (String) -> Unit) {
    var profile by remember(profileId) { mutableStateOf<ProfileDto?>(null) }
    LaunchedEffect(profileId) {
        profile = runCatching {
            withContext(Dispatchers.IO) { SocialRepository.loadProfile(profileId) }
        }.getOrNull()
    }
    TextButton(onClick = { onOpenProfile(profileId) }, contentPadding = PaddingValues(0.dp)) {
        Text(
            profile?.let { if (it.username.isNullOrBlank()) it.displayName else "${it.displayName} · @${it.username}" }
                ?: "Facehub member · ${profileId.take(8)}",
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun ProfileScreen(
    profileId: String,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val myId = FacehubBackend.client.auth.currentUserOrNull()?.id.orEmpty()
    val isMine = profileId == myId
    var profile by remember(profileId) { mutableStateOf<ProfileDto?>(null) }
    var posts by remember(profileId) { mutableStateOf<List<PostDto>>(emptyList()) }
    var loading by remember(profileId) { mutableStateOf(true) }
    var editing by remember(profileId) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var displayName by remember(profileId) { mutableStateOf("") }
    var username by remember(profileId) { mutableStateOf("") }
    var bio by remember(profileId) { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(profileId) {
        try {
            val loaded = withContext(Dispatchers.IO) {
                if (isMine) SocialRepository.ensureMyProfile() else SocialRepository.loadProfile(profileId)
            }
            profile = loaded
            displayName = loaded?.displayName.orEmpty()
            username = loaded?.username.orEmpty()
            bio = loaded?.bio.orEmpty()
            posts = withContext(Dispatchers.IO) { SocialRepository.loadPostsByAuthor(profileId) }
            if (loaded == null) feedback = "This profile is not available."
        } catch (e: Exception) {
            feedback = FacehubErrors.message(e, "Could not load this profile.")
        } finally { loading = false }
    }

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF0F4FF), Color(0xFFFAFBFF), Color(0xFFF2F5FF)))).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Profile", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (isMine && profile != null) {
                TextButton(onClick = { editing = !editing; feedback = null }) {
                    Icon(if (editing) Icons.Default.Close else Icons.Default.Edit, null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (editing) "Cancel" else "Edit")
                }
            }
        }
        if (loading) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (profile != null) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(76.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(profile?.displayName?.take(1)?.uppercase().orEmpty(), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (editing) {
                                OutlinedTextField(displayName, { displayName = it }, label = { Text("Display name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                OutlinedTextField(username, { username = it.lowercase().removePrefix("@") }, label = { Text("Username") }, prefix = { Text("@") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                OutlinedTextField(bio, { bio = it }, label = { Text("Bio") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 4)
                                Button(
                                    enabled = !saving && displayName.isNotBlank() && username.isNotBlank(),
                                    onClick = {
                                        saving = true
                                        scope.launch {
                                            try {
                                                withContext(Dispatchers.IO) { SocialRepository.saveMyProfile(username, displayName, bio) }
                                                profile = withContext(Dispatchers.IO) { SocialRepository.loadMyProfile() }
                                                editing = false
                                                feedback = "Profile saved successfully."
                                            } catch (e: Exception) {
                                                feedback = FacehubErrors.message(e, "Could not save your profile. Check whether the username is taken.")
                                            } finally { saving = false }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(if (saving) "Saving..." else "Save profile") }
                            } else {
                                Text(profile?.displayName.orEmpty(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                                Text("@${profile?.username?.ifBlank { "no_username" } ?: "no_username"}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                Text(profile?.bio?.ifBlank { "No bio added yet." } ?: "No bio added yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${posts.size} posts", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                item { Text("Posts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                if (posts.isEmpty()) item { Text("No posts yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(posts, key = { it.id }) { post ->
                    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(post.body)
                            Text(post.createdAt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        feedback?.let { Text(it, color = if (it.contains("saved")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun MenuScreen(modifier: Modifier = Modifier, onLogout: () -> Unit, onOpenProfile: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var username by remember { mutableStateOf("") }
    var profileLoading by remember { mutableStateOf(true) }
    val currentUserId = FacehubBackend.client.auth.currentUserOrNull()?.id.orEmpty()
    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { SocialRepository.loadMyProfile() } }
            .onSuccess { username = it?.username.orEmpty() }
            .onFailure { error = FacehubErrors.message(it, "Could not load your profile.") }
        profileLoading = false
    }
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your space", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text("Manage your profile and app preferences.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        ListItem(headlineContent = { Text("Your Facehub user ID", fontWeight = FontWeight.Bold) }, supportingContent = {
            SelectionContainer { Text(currentUserId) }
        }, leadingContent = { Icon(Icons.Default.Badge, null) })
        }
        Text("Share your username so people can find you in Facehub.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { onOpenProfile(currentUserId) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Person, null); Spacer(Modifier.width(8.dp)); Text("Open my profile")
        }
        Text("Your username", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = username,
            onValueChange = { username = it.lowercase().removePrefix("@") },
            label = { Text("@username") },
            supportingText = { Text("3–24 letters, numbers, or underscores. Must be unique.") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Button(
            enabled = !busy && !profileLoading && username.isNotBlank(),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { SocialRepository.updateMyUsername(username) }
                        username = username.trim().removePrefix("@").lowercase()
                        error = "Username saved. Other members can now find you."
                    } catch (e: Exception) {
                        error = FacehubErrors.message(e, "Could not save username. It may already be taken.")
                    } finally { busy = false }
                }
            }
        ) { Text(if (busy) "Saving..." else "Save username") }
        ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column {
                ListItem(headlineContent = { Text("Profile") }, leadingContent = { Icon(Icons.Default.Person, null) })
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                ListItem(headlineContent = { Text("Settings") }, leadingContent = { Icon(Icons.Default.Settings, null) })
            }
        }
        AppUpdateChecker()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        HorizontalDivider()
        Button(
            enabled = !busy, modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { FacehubBackend.client.auth.signOut() }
                        onLogout()
                    } catch (e: Exception) { error = FacehubErrors.message(e, "Could not sign out.") }
                    finally { busy = false }
                }
            }
        ) { Icon(Icons.Default.Logout, null); Spacer(Modifier.width(8.dp)); Text(if (busy) "Signing out..." else "Log out") }
    }
}
