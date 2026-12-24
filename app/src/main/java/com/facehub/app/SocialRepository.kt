package com.facehub.app

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PostDto(
    val id: String,
    @SerialName("author_id") val authorId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
data class NewPostDto(
    @SerialName("author_id") val authorId: String,
    val body: String
)

@Serializable
data class ChannelDto(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    val name: String,
    val description: String,
    @SerialName("is_public") val isPublic: Boolean
)

@Serializable
data class NewChannelDto(
    @SerialName("owner_id") val ownerId: String,
    val name: String,
    val description: String,
    @SerialName("is_public") val isPublic: Boolean = true
)

@Serializable
data class ChannelMembershipDto(
    @SerialName("channel_id") val channelId: String,
    @SerialName("user_id") val userId: String
)

@Serializable
data class MessageDto(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
data class ConversationDto(
    val id: String,
    @SerialName("created_by") val createdBy: String,
    @SerialName("is_group") val isGroup: Boolean = false,
    val title: String? = null
)

@Serializable
data class ProfileDto(
    val id: String,
    val username: String? = null,
    @SerialName("display_name") val displayName: String,
    val bio: String = ""
)

@Serializable
data class ProfileUsernameDto(
    val username: String
)

@Serializable
data class NewConversationDto(
    val id: String,
    @SerialName("created_by") val createdBy: String,
    @SerialName("is_group") val isGroup: Boolean = false,
    val title: String? = null
)

@Serializable
data class NewConversationMemberDto(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String
)

@Serializable
data class NewMessageDto(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String
)

object SocialRepository {
    private fun userId(): String =
        FacehubBackend.client.auth.currentUserOrNull()?.id
            ?: error("Your session has expired. Please sign in again.")

    suspend fun loadFeed(): List<PostDto> =
        FacehubBackend.client.from("posts").select().decodeList<PostDto>()

    suspend fun createPost(body: String) {
        FacehubBackend.client.from("posts").insert(
            NewPostDto(authorId = userId(), body = body.trim())
        )
    }

    suspend fun loadChannels(): List<ChannelDto> =
        FacehubBackend.client.from("channels").select().decodeList<ChannelDto>()

    suspend fun createChannel(name: String, description: String) {
        require(name.trim().isNotEmpty()) { "Enter a channel name." }
        require(name.trim().length <= 80) { "Channel names can be up to 80 characters." }
        FacehubBackend.client.from("channels").insert(
            NewChannelDto(
                ownerId = userId(),
                name = name.trim(),
                description = description.trim(),
                isPublic = true
            )
        )
    }

    suspend fun joinChannel(channelId: String) {
        FacehubBackend.client.from("channel_members").insert(
            ChannelMembershipDto(channelId = channelId, userId = userId())
        )
    }

    suspend fun findProfileByUsername(username: String): ProfileDto? {
        val normalized = username.trim().removePrefix("@").lowercase()
        require(normalized.matches(Regex("[a-z0-9_]{3,24}"))) {
            "Use a username with 3–24 letters, numbers, or underscores."
        }
        return FacehubBackend.client.from("profiles").select {
            filter { filter("username", FilterOperator.EQ, normalized) }
        }.decodeList<ProfileDto>().firstOrNull()
    }

    suspend fun loadMyProfile(): ProfileDto? =
        FacehubBackend.client.from("profiles").select {
            filter { filter("id", FilterOperator.EQ, userId()) }
        }.decodeList<ProfileDto>().firstOrNull()

    suspend fun updateMyUsername(username: String) {
        val normalized = username.trim().removePrefix("@").lowercase()
        require(normalized.matches(Regex("[a-z0-9_]{3,24}"))) {
            "Username must be 3–24 characters: letters, numbers, or underscores."
        }
        FacehubBackend.client.from("profiles").update(ProfileUsernameDto(normalized)) {
            filter { filter("id", FilterOperator.EQ, userId()) }
        }
    }

    suspend fun createDirectConversation(recipientUserId: String): String {
        val currentUserId = userId()
        val recipient = java.util.UUID.fromString(recipientUserId.trim()).toString()
        require(recipient != currentUserId) { "Choose another user's ID, not your own." }
        val conversationId = java.util.UUID.randomUUID().toString()
        FacehubBackend.client.from("conversations").insert(
            NewConversationDto(
                id = conversationId,
                createdBy = currentUserId,
                isGroup = false,
                title = null
            )
        )
        FacehubBackend.client.from("conversation_members").insert(
            listOf(
                NewConversationMemberDto(conversationId, currentUserId),
                NewConversationMemberDto(conversationId, recipient)
            )
        )
        return conversationId
    }

    suspend fun loadConversations(): List<ConversationDto> =
        FacehubBackend.client.from("conversations").select().decodeList<ConversationDto>()

    suspend fun loadMessages(conversationId: String? = null): List<MessageDto> {
        val query = FacehubBackend.client.from("messages")
        return if (conversationId.isNullOrBlank()) {
            query.select().decodeList<MessageDto>()
        } else {
            query.select {
                filter { filter("conversation_id", FilterOperator.EQ, conversationId) }
            }.decodeList<MessageDto>()
        }
    }

    suspend fun sendMessage(conversationId: String, body: String) {
        FacehubBackend.client.from("messages").insert(
            NewMessageDto(
                conversationId = conversationId.trim(),
                senderId = userId(),
                body = body.trim()
            )
        )
    }
}