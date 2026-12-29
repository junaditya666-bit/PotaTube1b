package com.potatube.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class Me(val uid: String, val name: String)

data class Msg(val id: String, val uid: String, val name: String, val text: String, val video: String?, val title: String?)

object Cloud {
    /** false bila app dibuild tanpa google-services.json. */
    var enabled = false
        private set
    var me by mutableStateOf<Me?>(null)
        private set

    /** Isi "subs", "likes", "saved" milik pengguna, selalu sinkron dengan server. */
    val library = mutableStateMapOf<String, List<Video>>()
    private var listeners = emptyList<ListenerRegistration>()
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()

    fun init(ctx: Context) {
        enabled = FirebaseApp.getApps(ctx).isNotEmpty()
        if (!enabled) return
        auth.addAuthStateListener { state ->
            me = state.currentUser?.let { Me(it.uid, it.email.orEmpty().substringBefore('@')) }
            listeners.forEach { it.remove() }
            listeners = emptyList()
            library.clear()
            val uid = me?.uid ?: return@addAuthStateListener
            listeners = listOf("subs", "likes", "saved").map { kind ->
                db.collection("users/$uid/$kind").addSnapshotListener { snap, _ ->
                    if (snap != null) library[kind] = snap.documents.map { it.video() }
                }
            }
        }
    }

    private fun DocumentSnapshot.video() = Video(
        getString("url").orEmpty(), getString("title").orEmpty(), getString("channel").orEmpty(),
        getString("channelUrl").orEmpty(), getString("thumb"),
    )

    /** ID dokumen dari URL video atau channel. */
    fun key(url: String) = url.trimEnd('/').substringAfterLast('/').substringAfter("v=").substringBefore('&')

    fun has(kind: String, url: String) = library[kind].orEmpty().any { key(it.url) == key(url) }

    fun toggle(kind: String, v: Video) {
        val uid = me?.uid ?: return
        if (v.url.isEmpty()) return
        val doc = db.document("users/$uid/$kind/${key(v.url)}")
        if (has(kind, v.url)) doc.delete()
        else doc.set(mapOf("url" to v.url, "title" to v.title, "channel" to v.channel, "channelUrl" to v.channelUrl, "thumb" to v.thumb))
    }

    // Firebase Auth tidak mengenal username, jadi dipetakan ke email buatan (sekaligus menjamin unik)
    private fun email(name: String) = "$name@potatube.app"

    suspend fun login(name: String, pass: String) {
        auth.signInWithEmailAndPassword(email(name), pass).await()
    }

    // NonCancellable: form daftar hilang begitu akun dibuat, tapi dokumen username tetap harus tersimpan
    suspend fun register(name: String, pass: String) {
        withContext(NonCancellable) {
            val user = auth.createUserWithEmailAndPassword(email(name), pass).await().user!!
            db.document("usernames/$name").set(mapOf("uid" to user.uid)).await()
        }
    }

    fun logout() = auth.signOut()

    fun listen(path: String, onData: (List<Msg>) -> Unit): ListenerRegistration =
        db.collection(path).orderBy("ts", Query.Direction.DESCENDING).limit(100).addSnapshotListener { snap, _ ->
            if (snap != null) onData(
                snap.documents.map {
                    Msg(
                        it.id, it.getString("uid").orEmpty(), it.getString("name").orEmpty(),
                        it.getString("text").orEmpty(), it.getString("video"), it.getString("title"),
                    )
                },
            )
        }

    fun send(path: String, text: String, video: Video? = null) {
        val user = me ?: return
        db.collection(path).add(
            mapOf(
                "uid" to user.uid, "name" to user.name, "text" to text,
                "video" to video?.url, "title" to video?.title, "ts" to FieldValue.serverTimestamp(),
            ),
        )
    }

    /** @return (room, username lawan bicara), atau null bila username tidak ada. */
    suspend fun openDm(name: String): Pair<String, String>? {
        val user = me ?: return null
        val other = db.document("usernames/$name").get().await().getString("uid") ?: return null
        if (other == user.uid) return null
        val members = listOf(user.uid, other).sorted()
        val room = members.joinToString("_")
        db.document("dms/$room")
            .set(mapOf("members" to members, "names" to mapOf(user.uid to user.name, other to name)), SetOptions.merge())
            .await()
        return room to name
    }

    fun dms(onData: (List<Pair<String, String>>) -> Unit): ListenerRegistration {
        val uid = me?.uid.orEmpty()
        return db.collection("dms").whereArrayContains("members", uid).addSnapshotListener { snap, _ ->
            if (snap != null) onData(
                snap.documents.map { doc ->
                    val names = doc.get("names") as? Map<*, *>
                    doc.id to (names?.entries?.firstOrNull { it.key != uid }?.value as? String ?: "?")
                },
            )
        }
    }
}
