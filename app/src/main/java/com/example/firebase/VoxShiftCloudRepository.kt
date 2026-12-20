package com.example.firebase

import com.example.audio.SavedVoiceClip
import com.example.audio.VoiceSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Authenticated Firestore repository targeting the provisioned named database ID.
 * Never self-authenticates; enforces fail-fast UID verification on every operation.
 */
class VoxShiftCloudRepository(private val db: FirebaseFirestore) {
    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeCustomPresets(userId: String): Flow<List<CloudVoicePreset>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/custom_presets"
        emitAll(
            db.collection("users").document(userId).collection("custom_presets")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudVoicePreset::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val logTarget = firestoreError ?: (error as? Exception)
                    if (logTarget != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(logTarget, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeClipMetadata(userId: String): Flow<List<CloudClipMeta>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/clips"
        emitAll(
            db.collection("users").document(userId).collection("clips")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudClipMeta::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val logTarget = firestoreError ?: (error as? Exception)
                    if (logTarget != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(logTarget, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun saveCustomPreset(name: String, settings: VoiceSettings): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/custom_presets"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(40)
            require(cleanName.isNotEmpty()) { "Preset name cannot be empty." }

            val docRef = db.collection("users").document(uid).collection("custom_presets").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "pitchSemitones" to settings.pitchSemitones.toDouble().coerceIn(-2.0, 14.0),
                "formantRatio" to settings.formantRatio.toDouble().coerceIn(0.90, 1.45),
                "breathiness" to settings.breathiness.toDouble().coerceIn(0.0, 1.0),
                "brightness" to settings.brightness.toDouble().coerceIn(-0.6, 1.0),
                "chestCutHz" to settings.chestCutHz.toDouble().coerceIn(60.0, 260.0),
                "warmth" to settings.warmth.toDouble().coerceIn(0.0, 1.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomPreset(presetId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/custom_presets/$presetId"
        return try {
            val uid = requireUserId()
            require(presetId.isNotBlank()) { "Preset ID cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("custom_presets").document(presetId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncClipMetadata(clip: SavedVoiceClip): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/clips/${clip.id}"
        return try {
            val uid = requireUserId()
            val safeId = clip.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64).ifBlank { "clip" }
            val docRef = db.collection("users").document(uid).collection("clips").document(safeId)
            docPath = docRef.path

            val payload = linkedMapOf<String, Any?>(
                "userId" to uid,
                "localClipId" to safeId,
                "title" to clip.title.trim().take(80).ifBlank { "Voice Clip" },
                "presetName" to clip.presetName.trim().take(40).ifBlank { "Custom" },
                "pitchSemitones" to clip.settings.pitchSemitones.toDouble().coerceIn(-2.0, 14.0),
                "formantRatio" to clip.settings.formantRatio.toDouble().coerceIn(0.90, 1.45),
                "breathiness" to clip.settings.breathiness.toDouble().coerceIn(0.0, 1.0),
                "brightness" to clip.settings.brightness.toDouble().coerceIn(-0.6, 1.0),
                "chestCutHz" to clip.settings.chestCutHz.toDouble().coerceIn(60.0, 260.0),
                "warmth" to clip.settings.warmth.toDouble().coerceIn(0.0, 1.0),
                "durationMs" to clip.durationMs.coerceIn(0L, 600000L),
                "fileSizeBytes" to clip.fileSizeBytes.coerceIn(0L, 50000000L),
                "originalPitchHz" to clip.originalPitchHz?.toDouble()?.takeIf { it in 40.0..600.0 },
                "shiftedPitchHz" to clip.shiftedPitchHz?.toDouble()?.takeIf { it in 40.0..1000.0 },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameClipMetadata(localClipId: String, newTitle: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/clips/$localClipId"
        return try {
            val uid = requireUserId()
            val safeId = localClipId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
            val cleanTitle = newTitle.trim().take(80)
            require(safeId.isNotBlank() && cleanTitle.isNotBlank()) { "Invalid clip rename input." }
            val docRef = db.collection("users").document(uid).collection("clips").document(safeId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteClipMetadata(localClipId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/clips/$localClipId"
        return try {
            val uid = requireUserId()
            val safeId = localClipId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
            require(safeId.isNotBlank()) { "Invalid clip ID." }
            val docRef = db.collection("users").document(uid).collection("clips").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
