package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.Creator
import com.example.data.model.CreatorDraft
import com.example.data.model.SavedCreator
import com.example.data.model.SocialPlatform
import com.example.data.model.SocialUrlNormalizer
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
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

class CreatorRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing creators.")
    }

    fun observePublicCreators(): Flow<List<Creator>> = flow {
        val uid = requireUserId()
        val path = "creators"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Creator::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyCreators(userId: String): Flow<List<Creator>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user query." }
        val path = "creators"
        emitAll(
            db.collection(path)
                .whereEqualTo("submittedBy", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Creator::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSavedCreators(userId: String): Flow<List<SavedCreator>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user query." }
        val path = "users/$userId/saved_creators"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("saved_creators")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedCreator::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.savedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCreator(draft: CreatorDraft): Result<String> {
        var docPath = "creators"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Please sign in with Google before adding a creator.")
            val validated = validateAndBuildFields(draft)
            val docRef = db.collection("creators").document()
            docPath = docRef.path

            val payload = (validated + mapOf(
                "submittedBy" to user.uid,
                "submittedByName" to (user.displayName?.take(80) ?: "Community Member"),
                "visibility" to "public",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCreator(creatorId: String, draft: CreatorDraft): Result<Unit> {
        var docPath = "creators/$creatorId"
        return try {
            requireUserId()
            require(creatorId.isNotBlank()) { "Creator ID cannot be blank." }
            val validated = validateAndBuildFields(draft)
            val docRef = db.collection("creators").document(creatorId)
            docPath = docRef.path

            val payload = (validated + mapOf(
                "updatedAt" to FieldValue.serverTimestamp()
            )).filterValues { it != null } as Map<String, Any>

            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCreator(creatorId: String): Result<Unit> {
        val docPath = "creators/$creatorId"
        return try {
            requireUserId()
            require(creatorId.isNotBlank()) { "Creator ID cannot be blank." }
            db.collection("creators").document(creatorId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleBookmark(
        userId: String,
        creator: Creator,
        isCurrentlySaved: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/saved_creators/${creator.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user bookmark write." }
            require(creator.id.isNotBlank()) { "Creator ID cannot be blank." }
            val docRef = db.collection("users")
                .document(userId)
                .collection("saved_creators")
                .document(creator.id)

            if (isCurrentlySaved) {
                docRef.delete().await()
            } else {
                val payload = mapOf(
                    "creatorId" to creator.id,
                    "creatorName" to creator.name.take(80),
                    "area" to creator.area.take(80),
                    "city" to creator.city.take(80),
                    "category" to creator.resolvedCategory().name,
                    "savedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isCurrentlySaved) OperationType.DELETE else OperationType.CREATE,
                docPath
            )
            Result.failure(e)
        }
    }

    private fun validateAndBuildFields(draft: CreatorDraft): Map<String, Any> {
        val name = draft.name.trim()
        val handle = draft.handle.trim()
        val area = draft.area.trim()
        val city = draft.city.trim()
        val state = draft.state.trim()
        val pincode = draft.pincode.trim()
        val bio = draft.bio.trim()

        require(name.length in 2..80) { "Creator name must be between 2 and 80 characters." }
        require(area.length in 2..80) { "Area / locality must be between 2 and 80 characters." }
        require(city.length in 2..80) { "City must be between 2 and 80 characters." }
        require(handle.length <= 60) { "Handle must be 60 characters or less." }
        require(state.length <= 60) { "State must be 60 characters or less." }
        require(pincode.length <= 15) { "PIN / postal code must be 15 characters or less." }
        require(bio.length <= 240) { "Bio must be 240 characters or less." }

        val youtubeUrl = SocialUrlNormalizer.normalize(SocialPlatform.YOUTUBE, draft.youtubeInput)
        val instagramUrl = SocialUrlNormalizer.normalize(SocialPlatform.INSTAGRAM, draft.instagramInput)
        val facebookUrl = SocialUrlNormalizer.normalize(SocialPlatform.FACEBOOK, draft.facebookInput)
        val xUrl = SocialUrlNormalizer.normalize(SocialPlatform.X, draft.xInput)
        val otherUrl = SocialUrlNormalizer.normalize(SocialPlatform.OTHER, draft.otherInput)

        val links = listOf(youtubeUrl, instagramUrl, facebookUrl, xUrl, otherUrl)
        require(links.all { it.length <= 300 }) { "Each profile link must be under 300 characters." }
        require(links.any { it.startsWith("https://") && it.length > 8 }) {
            "Add at least one YouTube, Instagram, Facebook, X, or website link."
        }

        val keywords = SocialUrlNormalizer.buildSearchKeywords(
            name = name,
            handle = handle,
            area = area,
            city = city,
            state = state,
            pincode = pincode
        )

        return mapOf(
            "name" to name,
            "handle" to handle,
            "category" to draft.category.name,
            "area" to area,
            "city" to city,
            "state" to state,
            "pincode" to pincode,
            "bio" to bio,
            "youtubeUrl" to youtubeUrl,
            "instagramUrl" to instagramUrl,
            "facebookUrl" to facebookUrl,
            "xUrl" to xUrl,
            "otherUrl" to otherUrl,
            "searchKeywords" to keywords
        )
    }
}
