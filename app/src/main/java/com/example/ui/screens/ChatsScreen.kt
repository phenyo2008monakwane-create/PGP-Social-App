package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.UiState
import com.example.model.UserPrivateProfile
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow

@Composable
fun ChatsScreen(
    myProfile: UserPrivateProfile,
    chatsState: UiState<List<ChatRoom>>,
    selectedChatId: String?,
    messagesState: UiState<List<ChatMessage>>,
    onSelectChat: (String?) -> Unit,
    onSendMessage: (ChatRoom, String) -> Unit,
    onBlockAndReport: (
        targetId: String,
        targetName: String,
        category: String,
        details: String,
        textPreview: String?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    when (chatsState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(chatsState.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is UiState.Success -> {
            val chats = chatsState.data
            val activeChat = chats.firstOrNull { it.id == selectedChatId }
            if (activeChat != null) {
                ChatThreadView(
                    myUid = myProfile.userId,
                    chat = activeChat,
                    messagesState = messagesState,
                    onBack = { onSelectChat(null) },
                    onSend = { text -> onSendMessage(activeChat, text) },
                    onBlockAndReport = onBlockAndReport,
                    modifier = modifier
                )
            } else {
                if (chats.isEmpty()) {
                    Box(
                        modifier = modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ChatBubbleOutline,
                                contentDescription = null,
                                tint = BotswanaSkyBlue,
                                modifier = Modifier.size(48.dp)
                            )
                            Text("No Connections Yet", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Follow a verified creator on the Discovery Feed to lock a permanent connection and spark an automatic Dumela icebreaker!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = modifier.fillMaxSize()
                    ) {
                        items(chats, key = { it.id }) { room ->
                            val otherIndex = if (room.participantUids.firstOrNull() == myProfile.userId) 1 else 0
                            val otherName = room.participantNames.getOrElse(otherIndex) { "Batswana Creator" }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                                    .clickable { onSelectChat(room.id) }
                                    .testTag("chat_room_${room.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = CircleShape,
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = otherName.take(1).uppercase(),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(otherName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = room.lastMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatThreadView(
    myUid: String,
    chat: ChatRoom,
    messagesState: UiState<List<ChatMessage>>,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onBlockAndReport: (
        targetId: String,
        targetName: String,
        category: String,
        details: String,
        textPreview: String?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val otherIdx = if (chat.participantUids.firstOrNull() == myUid) 1 else 0
    val otherUid = chat.participantUids.getOrElse(otherIdx) { "" }
    val otherName = chat.participantNames.getOrElse(otherIdx) { "Creator" }
    var draft by remember { mutableStateOf("") }
    var showBlockDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Chat Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(otherName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Permanent Connection",
                        style = MaterialTheme.typography.labelSmall,
                        color = BotswanaSkyBlue
                    )
                }
                IconButton(
                    onClick = { showBlockDialog = true },
                    modifier = Modifier.testTag("chat_block_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = "Block and report $otherName",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // Messages List
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (messagesState) {
                is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                is UiState.Error -> Text(
                    text = messagesState.message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.Center).padding(16.dp)
                )
                is UiState.Success -> {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(messagesState.data, key = { it.id }) { msg ->
                            when {
                                msg.systemMessage -> {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "★ ${msg.text}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                                msg.senderId == myUid -> {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        Surface(
                                            color = BotswanaSkyBlue,
                                            shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
                                        ) {
                                            Text(
                                                text = msg.text,
                                                color = Color.White,
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
                                        ) {
                                            Text(
                                                text = msg.text,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Message Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= 500) draft = it },
                placeholder = { Text("Say Dumela to $otherName...") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input")
            )
            IconButton(
                onClick = {
                    if (draft.isNotBlank()) {
                        onSend(draft.trim())
                        draft = ""
                    }
                },
                modifier = Modifier.testTag("send_chat_message_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send message",
                    tint = BotswanaSkyBlue
                )
            }
        }
    }

    if (showBlockDialog && otherUid.isNotBlank()) {
        val recentMessagesPreview = remember(messagesState, chat.lastMessage) {
            val msgs = (messagesState as? UiState.Success)?.data.orEmpty()
                .filter { !it.systemMessage }
                .takeLast(4)
            if (msgs.isNotEmpty()) {
                msgs.joinToString("\n") { "${it.senderName}: ${it.text}" }.take(600)
            } else {
                chat.lastMessage.takeIf { it.isNotBlank() }?.take(600)
            }
        }
        BlockAndReportDialog(
            targetName = otherName,
            onDismiss = { showBlockDialog = false },
            onConfirm = { category, details ->
                onBlockAndReport(otherUid, otherName, category, details, recentMessagesPreview)
                showBlockDialog = false
                onBack()
            }
        )
    }
}
