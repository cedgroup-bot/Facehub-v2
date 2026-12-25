package com.facehub.app

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.postgrest.query.Order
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
data class ProfileUpsertDto(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    val bio: String
)

@Serializable
data class CreateDirectConversationParams(
    @SerialName("p_recipient_user_id") val recipientUserId: String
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
    private const val MAX_POST_LENGTH = 5000
    private const val MAX_MESSAGE_LENGTH = 5000
    private const val MAX_CHANNEL_NAME_LENGTH = 80
    private const val MAX_CHANNEL_DESCRIPTION_LENGTH = 500

    private fun userId(): String =
        FacehubBackend.client.auth.currentUserOrNull()?.id
            ?: error("Your session has expired. Please sign in again.")

    private fun validatedBody(body: String, itemName: String, maxLength: Int): String {
        val normalized = body.trim()
        require(normalized.isNotEmpty()) { "Enter $itemName before sending." }
        require(normalized.length <= maxLength) {
            "$itemName can be up to $maxLength characters."
        }
        return normalized
    }

    fun normalizeConversationId(conversationId: String): String =
        try {
            java.util.UUID.fromString(conversationId.trim()).toString()
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("Choose a valid conversation before loading or sending messages.")
        }

    suspend fun loadFeed(): List<PostDto> =
        FacehubBackend.client.from("posts").select().decodeList<PostDto>()

    suspend fun createPost(body: String) {
        FacehubBackend.client.from("posts").insert(
            NewPostDto(authorId = userId(), body = validatedBody(body, "a post", MAX_POST_LENGTH))
        )
    }

    suspend fun loadChannels(): List<ChannelDto> =
        FacehubBackend.client.from("channels").select().decodeList<ChannelDto>()

    suspend fun createChannel(name: String, description: String) {
        val normalizedName = name.trim()
        val normalizedDescription = description.trim()
        require(normalizedName.isNotEmpty()) { "Enter a channel name." }
        require(normalizedName.length <= MAX_CHANNEL_NAME_LENGTH) {
            "Channel names can be up to $MAX_CHANNEL_NAME_LENGTH characters."
        }
        require(normalizedDescription.length <= MAX_CHANNEL_DESCRIPTION_LENGTH) {
            "Channel descriptions can be up to $MAX_CHANNEL_DESCRIPTION_LENGTH characters."
        }
        FacehubBackend.client.from("channels").insert(
            NewChannelDto(
                ownerId = userId(),
                name = normalizedName,
                description = normalizedDescription,
                isPublic = true
            )
        )
    }

    suspend fun joinChannel(channelId: String) {
        val normalizedId = try {
            java.util.UUID.fromString(channelId.trim()).toString()
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("This channel link is invalid. Refresh the channel list and try again.")
        }
        FacehubBackend.client.from("channel_members").insert(
            ChannelMembershipDto(channelId = normalizedId, userId = userId())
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

    suspend fun loadMyProfile(): ProfileDto? = loadProfile(userId())

    suspend fun ensureMyProfile(preferredDisplayName: String? = null): ProfileDto {
        val existing = loadMyProfile()
        if (existing != null) return existing
        val currentId = userId()
        val emailName = FacehubBackend.client.auth.currentUserOrNull()?.email
            ?.substringBefore("@")?.replace(Regex("[^A-Za-z0-9 ]"), " ")
            ?.trim()?.take(60).orEmpty()
        val suppliedName = preferredDisplayName?.trim()?.take(60).orEmpty()
        val initialName = suppliedName.ifBlank { emailName.ifBlank { "Facehub member" } }
        val initialUsername = "member_${currentId.replace("-", "").take(8)}"
        saveMyProfile(initialUsername, initialName, "")
        return loadMyProfile() ?: error("Your profile could not be created. Please try again.")
    }

    suspend fun loadProfile(profileId: String): ProfileDto? {
        val normalizedId = try {
            java.util.UUID.fromString(profileId.trim()).toString()
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("This profile link is invalid.")
        }
        return FacehubBackend.client.from("profiles").select {
            filter { filter("id", FilterOperator.EQ, normalizedId) }
        }.decodeList<ProfileDto>().firstOrNull()
    }

    suspend fun loadPostsByAuthor(profileId: String): List<PostDto> {
        val normalizedId = java.util.UUID.fromString(profileId.trim()).toString()
        return FacehubBackend.client.from("posts").select {
            filter { filter("author_id", FilterOperator.EQ, normalizedId) }
        }.decodeList<PostDto>()
    }

    suspend fun saveMyProfile(username: String, displayName: String, bio: String) {
        val normalized = username.trim().removePrefix("@").lowercase()
        val name = displayName.trim()
        val normalizedBio = bio.trim()
        require(normalized.matches(Regex("[a-z0-9_]{3,24}"))) {
            "Username must be 3–24 characters: letters, numbers, or underscores."
        }
        require(name.isNotBlank() && name.length <= 60) {
            "Display name must contain 1–60 characters."
        }
        require(normalizedBio.length <= 300) { "Bio can be up to 300 characters." }
        val existing = loadMyProfile()
        if (existing == null) {
            FacehubBackend.client.from("profiles").insert(
                ProfileUpsertDto(userId(), normalized, name, normalizedBio)
            )
        } else {
            FacehubBackend.client.postgrest["profiles"].update({
                set("username", normalized)
                set("display_name", name)
                set("bio", normalizedBio)
            }) {
                filter { filter("id", FilterOperator.EQ, userId()) }
            }
        }
    }

    suspend fun updateMyUsername(username: String) {
        val current = loadMyProfile()
        saveMyProfile(
            username = username,
            displayName = current?.displayName
                ?: FacehubBackend.client.auth.currentUserOrNull()?.email?.substringBefore("@").orEmpty(),
            bio = current?.bio.orEmpty()
        )
    }

    suspend fun createDirectConversation(recipientUserId: String): String {
        val currentUserId = userId()
        val recipient = try {
            java.util.UUID.fromString(recipientUserId.trim()).toString()
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("That member ID is invalid. Find the person by username and try again.")
        }
        require(recipient != currentUserId) { "Choose another account, not your own." }

        // A single database transaction creates both memberships and reuses an
        // existing direct conversation, making rapid taps and retries idempotent.
        return FacehubBackend.client.postgrest
            .rpc("create_direct_conversation", CreateDirectConversationParams(recipient))
            .decodeAs<String>()
    }

    suspend fun loadConversations(): List<ConversationDto> =
        FacehubBackend.client.from("conversations").select().decodeList<ConversationDto>()

    /**
     * Never issue an unfiltered messages query. An empty selection means that
     * no conversation is open, not that the UI should load every conversation.
     */
    const val MESSAGE_PAGE_SIZE = 50

    /**
     * Fetch a bounded page newest-first from the database, then reverse it
     * for chronological display. The conversation/created_at index supports
     * this access pattern and the stable id ordering handles timestamp ties.
     */
    suspend fun loadMessages(
        conversationId: String? = null,
        beforeCreatedAt: String? = null,
        beforeMessageId: String? = null,
        pageSize: Int = MESSAGE_PAGE_SIZE
    ): List<MessageDto> {
        if (conversationId.isNullOrBlank()) return emptyList()
        require(pageSize in 1..100) { "Message page size must be between 1 and 100." }
        val normalizedId = normalizeConversationId(conversationId)
        return FacehubBackend.client.from("messages").select {
            filter {
                filter("conversation_id", FilterOperator.EQ, normalizedId)
                if (!beforeCreatedAt.isNullOrBlank() && !beforeMessageId.isNullOrBlank()) {
                    or {
                        lt("created_at", beforeCreatedAt)
                        and {
                            eq("created_at", beforeCreatedAt)
                            lt("id", beforeMessageId)
                        }
                    }
                } else if (!beforeCreatedAt.isNullOrBlank()) {
                    filter("created_at", FilterOperator.LT, beforeCreatedAt)
                }
            }
            order("created_at", Order.DESCENDING)
            order("id", Order.DESCENDING)
            range(0L..(pageSize - 1).toLong())
        }.decodeList<MessageDto>().asReversed()
    }

    suspend fun sendMessage(conversationId: String, body: String) {
        val normalizedId = normalizeConversationId(conversationId)
        FacehubBackend.client.from("messages").insert(
            NewMessageDto(
                conversationId = normalizedId,
                senderId = userId(),
                body = validatedBody(body, "a message", MAX_MESSAGE_LENGTH)
            )
        )
    }
}