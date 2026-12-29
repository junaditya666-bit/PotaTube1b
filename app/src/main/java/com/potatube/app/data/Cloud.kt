package com.potatube.app.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.UnknownHostException

data class Me(val uid: String, val username: String)
data class UserRef(val uid: String, val username: String)
data class ChatMessage(val id: String, val uid: String, val username: String, val text: String, val video: VideoItem?, val time: Long)
data class Conversation(val otherUid: String, val otherName: String, val last: String, val time: Long)

fun Throwable.readable(): String = when (this) {
    is UnknownHostException, is FirebaseNetworkException -> "Tidak ada koneksi internet."
    else -> localizedMessage ?: javaClass.simpleName
}

/** Akun dan data di server: Firebase Auth + Firestore. */
object Cloud {
    /** false bila APK dibangun tanpa google-services.json. */
    var ready = false
        private set

    fun init(context: Context) {
        ready = FirebaseApp.getApps(context).isNotEmpty()
    }

    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    private val nameRule = Regex("^[a-z0-9][a-z0-9_]{2,19}$")

    // Firebase Auth butuh email; example.com adalah domain cadangan yang tidak bisa menerima surat.
    private fun email(username: String) = "$username@potatube.example.com"
    private fun normalize(username: String) = username.trim().lowercase()

    val me: Me?
        get() = if (!ready) null else auth.currentUser?.let { Me(it.uid, it.email.orEmpty().substringBefore('@')) }

    private fun requireMe(): Me = me ?: error("Masuk dulu di tab Pengguna.")

    fun session(): Flow<Me?> = if (!ready) flowOf(null) else callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(me) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun register(username: String, password: String): Unit = withContext(NonCancellable) {
        val u = normalize(username)
        require(nameRule.matches(u)) { "Username 3 sampai 20 karakter: huruf, angka, atau garis bawah." }
        require(password.length >= 6) { "Password minimal 6 karakter." }
        try {
            auth.createUserWithEmailAndPassword(email(u), password).await()
        } catch (e: FirebaseAuthUserCollisionException) {
            error("Username \"$u\" sudah dipakai. Pilih yang lain.")
        }
        saveProfile()
    }

    suspend fun login(username: String, password: String): Unit = withContext(NonCancellable) {
        val u = normalize(username)
        require(nameRule.matches(u) && password.isNotEmpty()) { "Isi username dan password dengan benar." }
        try {
            auth.signInWithEmailAndPassword(email(u), password).await()
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            error("Username atau password salah.")
        } catch (e: FirebaseAuthInvalidUserException) {
            error("Username atau password salah.")
        }
        runCatching { saveProfile() }
    }

    fun logout() {
        if (ready) auth.signOut()
    }

    private suspend fun saveProfile() {
        val m = me ?: return
        db.batch()
            .set(db.document("users/${m.uid}"), mapOf("username" to m.username), SetOptions.merge())
            .set(db.document("usernames/${m.username}"), mapOf("uid" to m.uid, "username" to m.username))
            .commit().await()
    }

    private fun <T : Any> Query.live(parse: (DocumentSnapshot) -> T?): Flow<List<T>> = callbackFlow {
        val registration = addSnapshotListener { snapshot, _ ->
            trySend(snapshot?.documents?.mapNotNull(parse).orEmpty())
        }
        awaitClose { registration.remove() }
    }

    // ---------- Langganan, suka, tersimpan ----------

    fun subscriptions(uid: String): Flow<List<ChannelItem>> =
        db.collection("users/$uid/subs").orderBy("ts", Query.Direction.DESCENDING).live { d ->
            d.getString("url")?.let { ChannelItem(it, d.getString("name").orEmpty(), d.getString("avatar").orEmpty()) }
        }

    /** kind: "likes" atau "saved". */
    fun videos(uid: String, kind: String): Flow<List<VideoItem>> =
        db.collection("users/$uid/$kind").orderBy("ts", Query.Direction.DESCENDING).live { d -> VideoItem.from(d.data) }

    suspend fun setSubscribed(channel: ChannelItem, on: Boolean) {
        val ref = db.document("users/${requireMe().uid}/subs/${channel.key}")
        if (on) ref.set(
            mapOf("url" to channel.url, "name" to channel.name, "avatar" to channel.avatar, "ts" to FieldValue.serverTimestamp())
        ).await() else ref.delete().await()
    }

    suspend fun setVideo(kind: String, video: VideoItem, on: Boolean) {
        val ref = db.document("users/${requireMe().uid}/$kind/${video.key}")
        if (on) ref.set(video.toMap() + ("ts" to FieldValue.serverTimestamp())).await() else ref.delete().await()
    }

    // ---------- Chat ----------

    private fun parseMessage(d: DocumentSnapshot) = ChatMessage(
        d.id,
        d.getString("uid").orEmpty(),
        d.getString("username").orEmpty(),
        d.getString("text").orEmpty(),
        VideoItem.from(d.get("video") as? Map<*, *>),
        d.getTimestamp("ts")?.toDate()?.time ?: System.currentTimeMillis()
    )

    private fun message(text: String, video: VideoItem?): Map<String, Any?> {
        val m = requireMe()
        return mapOf(
            "uid" to m.uid, "username" to m.username, "text" to text.trim().take(1000),
            "video" to video?.toMap(), "ts" to FieldValue.serverTimestamp()
        )
    }

    fun globalMessages(): Flow<List<ChatMessage>> =
        db.collection("globalChat").orderBy("ts", Query.Direction.DESCENDING).limit(100).live { parseMessage(it) }

    suspend fun sendGlobal(text: String, video: VideoItem? = null) {
        db.collection("globalChat").add(message(text, video)).await()
    }

    fun chatId(a: String, b: String) = listOf(a, b).sorted().joinToString("_")

    fun directMessages(chatId: String): Flow<List<ChatMessage>> =
        db.collection("dms/$chatId/messages").orderBy("ts", Query.Direction.DESCENDING).limit(100).live { parseMessage(it) }

    fun conversations(uid: String): Flow<List<Conversation>> =
        db.collection("dms").whereArrayContains("members", uid).live { d ->
            val other = (d.get("members") as? List<*>)?.firstOrNull { it != uid } as? String
            other?.let {
                val names = d.get("names") as? Map<*, *>
                Conversation(
                    it, names?.get(it) as? String ?: "?", d.getString("last").orEmpty(),
                    d.getTimestamp("ts")?.toDate()?.time ?: System.currentTimeMillis()
                )
            }
        }.map { list -> list.sortedByDescending { it.time } }

    suspend fun sendDirect(to: UserRef, text: String, video: VideoItem? = null) {
        val m = requireMe()
        val chat = db.document("dms/${chatId(m.uid, to.uid)}")
        db.batch()
            .set(
                chat,
                mapOf(
                    "members" to listOf(m.uid, to.uid),
                    "names" to mapOf(m.uid to m.username, to.uid to to.username),
                    "last" to (video?.title ?: text).take(80),
                    "ts" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            .set(chat.collection("messages").document(), message(text, video))
            .commit().await()
    }

    suspend fun searchUsers(prefix: String): List<UserRef> {
        val p = normalize(prefix)
        if (!ready || p.isEmpty() || !p.all { it.isLetterOrDigit() || it == '_' }) return emptyList()
        return db.collection("usernames").orderBy("username").startAt(p).endAt(p + "\uf8ff").limit(10).get().await()
            .documents.mapNotNull { d ->
                val uid = d.getString("uid") ?: return@mapNotNull null
                UserRef(uid, d.getString("username").orEmpty())
            }
    }
}
