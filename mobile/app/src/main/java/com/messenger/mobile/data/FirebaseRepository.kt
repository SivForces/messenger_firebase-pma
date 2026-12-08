package com.messenger.mobile.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.Instant

class FirebaseRepository {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val users = db.collection("users")
    private val chats = db.collection("chats")

    val currentUid: String? get() = auth.currentUser?.uid
    private fun uid(): String = currentUid ?: throw IllegalStateException("Login is not completed")

    // Firebase chce email, proto se username stava "hidden email"
    private fun email(username: String) = "${username.trim().lowercase()}@messenger.app"

    // ---------- Login ----------
    suspend fun register(username: String, displayName: String, password: String) {
        require(Regex("^[a-zA-Z0-9_]{3,32}$").matches(username)) {
            "Username: 3-32 characters, latin alphabet, numbers and _"
        }
        require(displayName.isNotBlank()) { "Type your name" }
        val result = auth.createUserWithEmailAndPassword(email(username), password).await()
        users.document(result.user!!.uid).set(
            mapOf(
                "username" to username.lowercase(),
                "displayName" to displayName,
                "phone" to null, "bio" to null, "birthDate" to null, "avatarUrl" to null,
                "showPhone" to false, "showBirthDate" to true, "showBio" to true
            )
        ).await()
    }

    suspend fun login(username: String, password: String) {
        auth.signInWithEmailAndPassword(email(username), password).await()
    }

    fun logout() = auth.signOut()

    // ---------- Profile ----------
    suspend fun me(): MeResponse {
        val doc = users.document(uid()).get().await()
        return (doc.toObject(MeResponse::class.java) ?: MeResponse()).copy(id = doc.id)
    }

    suspend fun updateMe(req: UpdateProfileRequest): MeResponse {
        users.document(uid()).update(
            mapOf(
                "displayName" to req.displayName,
                "phone" to req.phone?.ifBlank { null },
                "bio" to req.bio?.ifBlank { null },
                "birthDate" to req.birthDate
            )
        ).await()
        return me()
    }

    // ---------- User search ----------
    suspend fun searchUsers(q: String): List<UserSummary> {
        val s = q.trim().lowercase()
        val myId = uid()
        return users.orderBy("username").startAt(s).endAt(s + "\uf8ff").limit(20)
            .get().await().documents
            .filter { it.id != myId }
            .map {
                UserSummary(
                    it.id, it.getString("username").orEmpty(),
                    it.getString("displayName").orEmpty(), it.getString("avatarUrl")
                )
            }
    }

    // ---------- Chats ----------
    // id chatu = dva uid pres "_"
    suspend fun createChat(partner: UserSummary): ChatDto {
        val self = me()
        val chatId = listOf(self.id, partner.id).sorted().joinToString("_")
        val ref = chats.document(chatId)
        if (!ref.get().await().exists()) {
            // Firestore nema JOIN, proto jmena se kopiruji do chatu
            ref.set(
                mapOf(
                    "members" to listOf(self.id, partner.id),
                    "names" to mapOf(self.id to self.displayName, partner.id to partner.displayName),
                    "usernames" to mapOf(self.id to self.username, partner.id to partner.username),
                    "unread" to mapOf(self.id to 0, partner.id to 0),
                    "lastText" to null,
                    "lastAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        return ChatDto(chatId, partner, null, 0, null, Instant.now().toString())
    }

    // Flow: Firestore odesila novy seznam sam, kdyz se neco zmeni
    fun chatsFlow(): Flow<List<ChatDto>> = callbackFlow {
        val myId = uid()
        val reg = chats.whereArrayContains("members", myId)
            .addSnapshotListener { snap, e ->
                if (e != null) { close(e); return@addSnapshotListener }
                val list = snap?.documents.orEmpty()
                    .mapNotNull { it.toChat(myId) }
                    .sortedByDescending { it.updatedAt }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    private fun DocumentSnapshot.toChat(myId: String): ChatDto? {
        val members = get("members") as? List<*> ?: return null
        val partnerId = members.firstOrNull { it != myId } as? String ?: return null
        val names = get("names") as? Map<*, *>
        val usernames = get("usernames") as? Map<*, *>
        val unread = (get("unread") as? Map<*, *>)?.get(myId) as? Long ?: 0L
        val muted = (get("mutedUntil") as? Map<*, *>)?.get(myId) as? Timestamp
        val time = getTimestamp("lastAt", ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.toInstant()?.toString() ?: Instant.now().toString()
        val lastText = getString("lastText")
        return ChatDto(
            id = id,
            partner = UserSummary(
                partnerId,
                usernames?.get(partnerId) as? String ?: "",
                names?.get(partnerId) as? String ?: "?",
                null
            ),
            lastMessage = lastText?.let { MessageDto("", id, "", "text", it, time) },
            unreadCount = unread,
            mutedUntil = muted?.toDate()?.toInstant()?.toString(),
            updatedAt = time
        )
    }

    // ---------- Messages ----------
    fun messagesFlow(chatId: String): Flow<List<MessageDto>> = callbackFlow {
        val reg = chats.document(chatId).collection("messages")
            .orderBy("createdAt").limitToLast(100)
            .addSnapshotListener { snap, e ->
                if (e != null) { close(e); return@addSnapshotListener }
                trySend(snap?.documents.orEmpty().map { it.toMessage(chatId) })
            }
        awaitClose { reg.remove() }
    }

    private fun DocumentSnapshot.toMessage(chatId: String) = MessageDto(
        id = id, chatId = chatId,
        senderId = getString("senderId").orEmpty(),
        type = getString("type") ?: "text",
        text = getString("text"),
        createdAt = getTimestamp("createdAt", ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.toInstant()?.toString() ?: Instant.now().toString()
    )

    suspend fun sendMessage(chatId: String, partnerId: String, text: String) {
        val chatRef = chats.document(chatId)
        val msgRef = chatRef.collection("messages").document()
        db.batch().apply {
            set(msgRef, mapOf(
                "senderId" to uid(), "type" to "text", "text" to text,
                "createdAt" to FieldValue.serverTimestamp()
            ))
            update(chatRef, mapOf(
                "lastText" to text,
                "lastAt" to FieldValue.serverTimestamp(),
                "unread.$partnerId" to FieldValue.increment(1)
            ))
        }.commit().await()
    }

    suspend fun markRead(chatId: String) {
        chats.document(chatId).update("unread.${uid()}", 0).await()
    }
}