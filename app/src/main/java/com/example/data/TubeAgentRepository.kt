package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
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

class TubeAgentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your studio.")

    private fun checkMatchesUser(userId: String) {
        val signedIn = requireUserId()
        check(signedIn == userId) { "Signed-in account changed. Please retry." }
    }

    fun observeProfile(userId: String): Flow<ChannelProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        ChannelProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeProjects(userId: String): Flow<List<VideoProject>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val colRef = db.collection("users").document(userId).collection("projects")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        parseProject(doc)
                    }.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseProject(doc: DocumentSnapshot): VideoProject? {
        val data = doc.data ?: return null
        val rawScenes = data["scenes"] as? List<*> ?: emptyList<Any>()
        val parsedScenes = rawScenes.mapNotNull { entry ->
            (entry as? Map<String, Any?>)?.let { SceneItem.fromMap(it) }
        }
        val rawTips = (data["retentionTips"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val rawAltTitles = (data["altTitles"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val rawTags = (data["seoTags"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val rawHashtags = (data["hashtags"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()

        return VideoProject(
            id = doc.id,
            userId = (data["userId"] as? String).orEmpty(),
            title = (data["title"] as? String).orEmpty(),
            sourceType = (data["sourceType"] as? String) ?: SourceType.TOPIC.name,
            sourceInput = (data["sourceInput"] as? String).orEmpty(),
            format = (data["format"] as? String) ?: VideoFormat.VIDEO_16_9.name,
            tone = (data["tone"] as? String) ?: "Energetic & Clear",
            status = (data["status"] as? String) ?: ProjectStatus.REVIEW.name,
            hookScore = (data["hookScore"] as? Number)?.toLong() ?: 0L,
            estimatedDurationSec = (data["estimatedDurationSec"] as? Number)?.toLong() ?: 0L,
            strategySummary = (data["strategySummary"] as? String).orEmpty(),
            targetAudience = (data["targetAudience"] as? String).orEmpty(),
            angle = (data["angle"] as? String).orEmpty(),
            retentionTips = rawTips,
            altTitles = rawAltTitles,
            seoDescription = (data["seoDescription"] as? String).orEmpty(),
            seoTags = rawTags,
            hashtags = rawHashtags,
            thumbnailHeadline = (data["thumbnailHeadline"] as? String).orEmpty(),
            thumbnailPrompt = (data["thumbnailPrompt"] as? String).orEmpty(),
            thumbnailMood = (data["thumbnailMood"] as? String).orEmpty(),
            cta = (data["cta"] as? String).orEmpty(),
            scenes = parsedScenes,
            scheduledAtEpochMs = (data["scheduledAtEpochMs"] as? Number)?.toLong(),
            notes = data["notes"] as? String,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        )
    }

    suspend fun saveProfile(
        userId: String,
        channelName: String,
        niche: String,
        defaultTone: String,
        targetAudience: String,
        speechRate: Double,
        speechPitch: Double,
        existsAlready: Boolean,
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            checkMatchesUser(userId)
            val safeName = channelName.trim().ifBlank { "My Creator Channel" }.take(80)
            val safeNiche = niche.trim().take(80)
            val safeTone = defaultTone.trim().take(60)
            val safeAudience = targetAudience.trim().take(120)
            val safeRate = speechRate.coerceIn(0.5, 2.0)
            val safePitch = speechPitch.coerceIn(0.5, 2.0)

            val docRef = db.collection("users").document(userId)
            if (existsAlready) {
                docRef.update(
                    mapOf(
                        "channelName" to safeName,
                        "niche" to safeNiche,
                        "defaultTone" to safeTone,
                        "targetAudience" to safeAudience,
                        "speechRate" to safeRate,
                        "speechPitch" to safePitch,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to userId,
                        "channelName" to safeName,
                        "niche" to safeNiche,
                        "defaultTone" to safeTone,
                        "targetAudience" to safeAudience,
                        "speechRate" to safeRate,
                        "speechPitch" to safePitch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existsAlready) OperationType.UPDATE else OperationType.CREATE,
                docPath,
            )
            Result.failure(e)
        }
    }

    suspend fun createProject(userId: String, project: VideoProject): Result<String> {
        var docPath = "users/$userId/projects"
        return try {
            checkMatchesUser(userId)
            val docRef = db.collection("users").document(userId).collection("projects").document()
            docPath = docRef.path

            val safeScenes = project.scenes.take(20).map { it.toMap() }
            val totalSec = safeScenes.sumOf { (it["durationSec"] as? Number)?.toLong() ?: 0L }
                .coerceIn(0L, 3600L)

            val rawMap = mutableMapOf<String, Any?>(
                "userId" to userId,
                "title" to project.title.trim().ifBlank { "Untitled Video Project" }.take(160),
                "sourceType" to SourceType.fromRaw(project.sourceType).name,
                "sourceInput" to project.sourceInput.trim().ifBlank { "Creator topic" }.take(2000),
                "format" to VideoFormat.fromRaw(project.format).name,
                "tone" to project.tone.trim().ifBlank { "Energetic & Clear" }.take(60),
                "status" to ProjectStatus.fromRaw(project.status).name,
                "hookScore" to project.hookScore.coerceIn(0L, 100L),
                "estimatedDurationSec" to (if (totalSec > 0L) totalSec else project.estimatedDurationSec).coerceIn(0L, 3600L),
                "strategySummary" to project.strategySummary.trim().take(2000),
                "targetAudience" to project.targetAudience.trim().take(300),
                "angle" to project.angle.trim().take(500),
                "retentionTips" to project.retentionTips.map { it.trim().take(240) }.filter { it.isNotBlank() }.take(10),
                "altTitles" to project.altTitles.map { it.trim().take(160) }.filter { it.isNotBlank() }.take(6),
                "seoDescription" to project.seoDescription.trim().take(5000),
                "seoTags" to project.seoTags.map { it.trim().take(60) }.filter { it.isNotBlank() }.take(25),
                "hashtags" to project.hashtags.map { it.trim().take(50) }.filter { it.isNotBlank() }.take(15),
                "thumbnailHeadline" to project.thumbnailHeadline.trim().take(120),
                "thumbnailPrompt" to project.thumbnailPrompt.trim().take(1500),
                "thumbnailMood" to project.thumbnailMood.trim().take(120),
                "cta" to project.cta.trim().take(500),
                "scenes" to safeScenes,
                "scheduledAtEpochMs" to project.scheduledAtEpochMs?.coerceAtLeast(0L),
                "notes" to project.notes?.trim()?.take(1000)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProjectFields(
        userId: String,
        projectId: String,
        fields: Map<String, Any>,
    ): Result<Unit> {
        val docPath = "users/$userId/projects/$projectId"
        return try {
            checkMatchesUser(userId)
            require(projectId.isNotBlank()) { "Project ID must not be blank." }
            val payload = HashMap<String, Any>(fields)
            payload["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .update(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(userId: String, projectId: String): Result<Unit> {
        val docPath = "users/$userId/projects/$projectId"
        return try {
            checkMatchesUser(userId)
            require(projectId.isNotBlank()) { "Project ID must not be blank." }
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
