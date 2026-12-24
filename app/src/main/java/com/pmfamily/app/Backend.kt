package com.pmfamily.app

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

data class CloudItem(val id: String, val ct: String)

/**
 * Everything that talks to Firebase. Firestore only ever receives scrambled (encrypted) content.
 * Layout in Phase 1:
 *   users/{uid}/meta/keys   -> the recovery copy of the account key (encrypted)
 *   users/{uid}/items/{id}  -> encrypted test notes
 */
object Backend {
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()

    /** People type a username. Firebase wants an email, so each username gets a hidden one. */
    fun emailFor(username: String): String = username.trim().lowercase() + "@pmfamily.example"

    val uid: String? get() = auth.currentUser?.uid
    val username: String get() = auth.currentUser?.email?.substringBefore("@") ?: ""

    suspend fun login(username: String, password: String) {
        auth.signInWithEmailAndPassword(emailFor(username), password).await()
    }

    fun signOut() = auth.signOut()

    private fun keysDoc(uid: String) =
        db.collection("users").document(uid).collection("meta").document("keys")

    suspend fun getRecovery(uid: String): String? {
        val d = keysDoc(uid).get().await()
        return if (d.exists()) d.getString("recoveryWrapped") else null
    }

    suspend fun putRecovery(uid: String, wrappedBase64: String) {
        keysDoc(uid).set(
            mapOf(
                "recoveryWrapped" to wrappedBase64,
                "v" to 1,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun addItem(uid: String, ctBase64: String) {
        db.collection("users").document(uid).collection("items").add(
            mapOf(
                "type" to "test",
                "ct" to ctBase64,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    fun listenItems(
        uid: String,
        onResult: (List<CloudItem>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration {
        return db.collection("users").document(uid).collection("items")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    onError(e.message ?: "Could not read data")
                    return@addSnapshotListener
                }
                if (snap != null) {
                    onResult(snap.documents.map { CloudItem(it.id, it.getString("ct") ?: "") })
                }
            }
    }
}
