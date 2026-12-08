package com.messenger.mobile.data

data class MeResponse(
    val id: String = "", val username: String = "", val displayName: String = "",
    val phone: String? = null, val bio: String? = null, val birthDate: String? = null,
    val avatarUrl: String? = null,
    val showPhone: Boolean = false, val showBirthDate: Boolean = true, val showBio: Boolean = true
)

data class UserSummary(val id: String, val username: String, val displayName: String, val avatarUrl: String?)

data class MessageDto(
    val id: String, val chatId: String, val senderId: String,
    val type: String, val text: String?, val createdAt: String
)

data class ChatDto(
    val id: String, val partner: UserSummary, val lastMessage: MessageDto?,
    val unreadCount: Long, val mutedUntil: String?, val updatedAt: String
)

data class UpdateProfileRequest(
    val displayName: String, val phone: String?, val bio: String?, val birthDate: String?
)