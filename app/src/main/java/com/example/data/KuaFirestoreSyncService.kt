package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class RemoteStaffRecord(
    val docId: String,
    val ownerUid: String,
    val account: StaffAccount
)

data class RemoteScheduleBatch(
    val schedules: List<MarriageSchedule>,
    val isFromCache: Boolean
)

data class RemoteWorkspaceSnapshot(
    val villages: List<Village>,
    val staffAccounts: List<StaffAccount>,
    val reminderSettings: ReminderSettings?,
    val schedules: List<MarriageSchedule>,
    val hasForeignWorkspaceData: Boolean = false,
    val hasOwnCloudData: Boolean = false,
    val isBootstrapAdmin: Boolean = false,
    val schedulesQueryVerified: Boolean = false
)

class KuaFirestoreSyncService(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val remoteStaffDocIdByLocalId = ConcurrentHashMap<String, String>()
    private val remoteStaffOwnerByLocalId = ConcurrentHashMap<String, String>()

    private fun currentUid(): String? = auth.currentUser?.uid
    private fun currentVerifiedEmailLower(): String? {
        val user = auth.currentUser ?: return null
        if (!user.isEmailVerified) return null
        return user.email?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
    }

    private fun sanitizeDocId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "doc_default" }

    fun villageDocId(ownerUid: String, villageCode: String): String =
        sanitizeDocId("${ownerUid}_${villageCode}")

    fun staffDocId(ownerUid: String, localId: String): String =
        sanitizeDocId("${ownerUid}_${localId}")

    fun settingsDocId(ownerUid: String): String =
        sanitizeDocId("config_${ownerUid}")

    fun scheduleDocId(scheduleId: String): String =
        sanitizeDocId(scheduleId)

    suspend fun upsertUserProfile(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Belum login Google."))
        val uid = user.uid
        val path = "users/$uid"
        val email = user.email?.trim()?.lowercase(Locale.ROOT)?.take(150)
            ?.takeIf { it.length >= 3 } ?: "user@kuadonorojo.id"
        val displayName = user.displayName?.trim()?.take(100)
            ?.takeIf { it.isNotBlank() } ?: email.substringBefore("@").take(100).ifBlank { "Petugas KUA" }

        return try {
            val docRef = db.collection(COL_USERS).document(uid)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val updateData = mapOf<String, Any?>(
                    "email" to email,
                    "displayName" to displayName,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updateData).await()
            } else {
                val createData = mapOf<String, Any?>(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "role" to UserRole.MODIN.code,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createData).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeOwnedVillages(uid: String): Flow<List<Village>> {
        val query = db.collection(COL_VILLAGES).whereEqualTo("createdByUid", uid)
        return observeVillageQuery(query, "$COL_VILLAGES?createdByUid=$uid")
    }

    fun observeSharedVillages(): Flow<List<Village>> {
        val email = currentVerifiedEmailLower() ?: return flowOf(emptyList())
        val query = db.collection(COL_VILLAGES).whereArrayContains("allowedReaderEmails", email)
        return observeVillageQuery(query, "$COL_VILLAGES?allowedReaderEmails=$email")
    }

    private fun observeVillageQuery(query: Query, path: String): Flow<List<Village>> =
        query.snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { parseVillage(it) }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }

    fun observeOwnedStaffAccounts(uid: String): Flow<List<RemoteStaffRecord>> {
        val query = db.collection(COL_STAFF).whereEqualTo("ownerUid", uid)
        return observeStaffQuery(query, "$COL_STAFF?ownerUid=$uid")
    }

    fun observeInvitedStaffAccounts(): Flow<List<RemoteStaffRecord>> {
        val email = currentVerifiedEmailLower() ?: return flowOf(emptyList())
        val query = db.collection(COL_STAFF).whereEqualTo("googleEmail", email)
        return observeStaffQuery(query, "$COL_STAFF?googleEmail=$email")
    }

    fun observeTeamStaffAccounts(): Flow<List<RemoteStaffRecord>> {
        val email = currentVerifiedEmailLower() ?: return flowOf(emptyList())
        val query = db.collection(COL_STAFF).whereArrayContains("allowedReaderEmails", email)
        return observeStaffQuery(query, "$COL_STAFF?allowedReaderEmails=$email")
    }

    private fun observeStaffQuery(query: Query, path: String): Flow<List<RemoteStaffRecord>> =
        query.snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val record = parseStaffRecord(doc)
                    if (record != null) {
                        remoteStaffDocIdByLocalId[record.account.id] = record.docId
                        remoteStaffOwnerByLocalId[record.account.id] = record.ownerUid
                    }
                    record
                }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }

    fun observeOwnedReminderSettings(uid: String): Flow<ReminderSettings?> {
        val query = db.collection(COL_SETTINGS).whereEqualTo("ownerUid", uid)
        return observeSettingsQuery(query, "$COL_SETTINGS?ownerUid=$uid")
    }

    fun observeSharedReminderSettings(): Flow<ReminderSettings?> {
        val email = currentVerifiedEmailLower() ?: return flowOf(null)
        val query = db.collection(COL_SETTINGS).whereArrayContains("allowedReaderEmails", email)
        return observeSettingsQuery(query, "$COL_SETTINGS?allowedReaderEmails=$email")
    }

    private fun observeSettingsQuery(query: Query, path: String): Flow<ReminderSettings?> =
        query.snapshots()
            .map { snapshot ->
                snapshot.documents.firstOrNull()?.let { parseReminderSettings(it) }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }

    fun observeAllSchedulesForBootstrapAdmin(): Flow<RemoteScheduleBatch> {
        if (currentVerifiedEmailLower() != BOOTSTRAP_ADMIN_EMAIL) {
            return flowOf(RemoteScheduleBatch(emptyList(), isFromCache = true))
        }
        val query = db.collection(COL_SCHEDULES)
        return observeScheduleQuery(query, "$COL_SCHEDULES?scope=bootstrap_admin")
    }

    fun observeOwnedSchedules(uid: String): Flow<RemoteScheduleBatch> {
        val query = db.collection(COL_SCHEDULES).whereEqualTo("createdByUid", uid)
        return observeScheduleQuery(query, "$COL_SCHEDULES?createdByUid=$uid")
    }

    fun observeSharedSchedules(): Flow<RemoteScheduleBatch> {
        val email = currentVerifiedEmailLower() ?: return flowOf(RemoteScheduleBatch(emptyList(), isFromCache = true))
        val query = db.collection(COL_SCHEDULES).whereArrayContains("allowedMemberEmails", email)
        return observeScheduleQuery(query, "$COL_SCHEDULES?allowedMemberEmails=$email")
    }

    private suspend fun Query.getServerFirstDocuments(): List<DocumentSnapshot> {
        return try {
            get(Source.SERVER).await().documents
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            get(Source.DEFAULT).await().documents
        }
    }

    private fun observeScheduleQuery(query: Query, path: String): Flow<RemoteScheduleBatch> =
        query.snapshots()
            .map { snapshot ->
                RemoteScheduleBatch(
                    schedules = snapshot.documents.mapNotNull { doc -> runCatching { parseSchedule(doc) }.getOrNull() },
                    isFromCache = snapshot.metadata.isFromCache
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }

    suspend fun pullAllRemoteDataOnce(uid: String): Result<RemoteWorkspaceSnapshot> {
        if (currentUid() == null) return Result.failure(IllegalStateException("Belum login Google."))
        val email = currentVerifiedEmailLower()
        val isBootstrapAdmin = email == BOOTSTRAP_ADMIN_EMAIL

        return try {
            val villageMap = linkedMapOf<String, Village>()
            val staffMap = linkedMapOf<String, StaffAccount>()
            val scheduleMap = linkedMapOf<String, MarriageSchedule>()
            var latestSettings: ReminderSettings? = null
            var hasForeignWorkspaceData = false
            var hasOwnCloudData = false

            fun ingestVillages(docs: List<DocumentSnapshot>) {
                docs.forEach { doc ->
                    runCatching {
                        val creator = readString(doc, "createdByUid")
                        if (creator == uid) hasOwnCloudData = true
                        else if (creator.isNotBlank()) hasForeignWorkspaceData = true
                        parseVillage(doc)?.let { v ->
                            val existing = villageMap[v.code]
                            if (existing == null || v.updatedAt >= existing.updatedAt) {
                                villageMap[v.code] = v
                            }
                        }
                    }
                }
            }

            fun ingestStaff(docs: List<DocumentSnapshot>) {
                docs.mapNotNull { doc ->
                    runCatching {
                        parseStaffRecord(doc)?.also { rec ->
                            if (rec.ownerUid == uid) hasOwnCloudData = true
                            else if (rec.ownerUid.isNotBlank()) hasForeignWorkspaceData = true
                            remoteStaffDocIdByLocalId[rec.account.id] = rec.docId
                            remoteStaffOwnerByLocalId[rec.account.id] = rec.ownerUid
                        }
                    }.getOrNull()
                }.forEach { rec ->
                    val existing = staffMap[rec.account.id]
                    if (existing == null || rec.account.updatedAt >= existing.updatedAt) {
                        staffMap[rec.account.id] = rec.account
                    }
                }
            }

            fun ingestSettings(docs: List<DocumentSnapshot>) {
                docs.forEach { doc ->
                    runCatching {
                        val owner = readString(doc, "ownerUid")
                        if (owner == uid) hasOwnCloudData = true
                        else if (owner.isNotBlank()) hasForeignWorkspaceData = true
                        val s = parseReminderSettings(doc)
                        val current = latestSettings
                        if (current == null || s.updatedAt >= current.updatedAt) {
                            latestSettings = s
                        }
                    }
                }
            }

            fun ingestSchedules(docs: List<DocumentSnapshot>) {
                docs.forEach { doc ->
                    runCatching {
                        val creator = readString(doc, "createdByUid")
                        if (creator == uid) hasOwnCloudData = true
                        else if (creator.isNotBlank()) hasForeignWorkspaceData = true
                        parseSchedule(doc)?.let { s ->
                            val existing = scheduleMap[s.id]
                            if (existing == null || s.updatedAt >= existing.updatedAt) {
                                scheduleMap[s.id] = s
                            }
                        }
                    }
                }
            }

            var scheduleQuerySucceeded = false
            var firstScheduleError: Throwable? = null

            if (isBootstrapAdmin) {
                runCatching { db.collection(COL_VILLAGES).getServerFirstDocuments() }.onSuccess(::ingestVillages)
                runCatching { db.collection(COL_STAFF).getServerFirstDocuments() }.onSuccess(::ingestStaff)
                runCatching { db.collection(COL_SETTINGS).getServerFirstDocuments() }.onSuccess(::ingestSettings)
                runCatching { db.collection(COL_SCHEDULES).getServerFirstDocuments() }
                    .onSuccess { docs ->
                        scheduleQuerySucceeded = true
                        ingestSchedules(docs)
                    }
                    .onFailure { err ->
                        if (err is CancellationException) throw err
                        firstScheduleError = err
                        runCatching {
                            db.collection(COL_SCHEDULES).whereEqualTo("createdByUid", uid).getServerFirstDocuments()
                        }.onSuccess { docs ->
                            scheduleQuerySucceeded = true
                            ingestSchedules(docs)
                        }
                        if (!email.isNullOrBlank()) {
                            runCatching {
                                db.collection(COL_SCHEDULES).whereArrayContains("allowedMemberEmails", email).getServerFirstDocuments()
                            }.onSuccess { docs ->
                                scheduleQuerySucceeded = true
                                ingestSchedules(docs)
                            }
                        }
                    }
            } else {
                runCatching {
                    db.collection(COL_VILLAGES).whereEqualTo("createdByUid", uid).getServerFirstDocuments()
                }.onSuccess(::ingestVillages)
                runCatching {
                    db.collection(COL_STAFF).whereEqualTo("ownerUid", uid).getServerFirstDocuments()
                }.onSuccess(::ingestStaff)
                runCatching {
                    db.collection(COL_SETTINGS).whereEqualTo("ownerUid", uid).getServerFirstDocuments()
                }.onSuccess(::ingestSettings)
                runCatching {
                    db.collection(COL_SCHEDULES).whereEqualTo("createdByUid", uid).getServerFirstDocuments()
                }.onSuccess { docs ->
                    scheduleQuerySucceeded = true
                    ingestSchedules(docs)
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    if (firstScheduleError == null) firstScheduleError = err
                }

                if (!email.isNullOrBlank()) {
                    runCatching {
                        db.collection(COL_VILLAGES).whereArrayContains("allowedReaderEmails", email).getServerFirstDocuments()
                    }.onSuccess(::ingestVillages)
                    runCatching {
                        db.collection(COL_STAFF).whereEqualTo("googleEmail", email).getServerFirstDocuments()
                    }.onSuccess(::ingestStaff)
                    runCatching {
                        db.collection(COL_STAFF).whereArrayContains("allowedReaderEmails", email).getServerFirstDocuments()
                    }.onSuccess(::ingestStaff)
                    runCatching {
                        db.collection(COL_SETTINGS).whereArrayContains("allowedReaderEmails", email).getServerFirstDocuments()
                    }.onSuccess(::ingestSettings)
                    runCatching {
                        db.collection(COL_SCHEDULES).whereArrayContains("allowedMemberEmails", email).getServerFirstDocuments()
                    }.onSuccess { docs ->
                        scheduleQuerySucceeded = true
                        ingestSchedules(docs)
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        if (firstScheduleError == null) firstScheduleError = err
                    }
                }
            }

            if (!scheduleQuerySucceeded && firstScheduleError != null) {
                val err = firstScheduleError as? Exception ?: IllegalStateException(firstScheduleError?.message)
                handleFirestoreError(err, OperationType.LIST, "$COL_SCHEDULES/pull_$uid")
                return Result.failure(err)
            }

            Result.success(
                RemoteWorkspaceSnapshot(
                    villages = villageMap.values.toList(),
                    staffAccounts = staffMap.values.toList(),
                    reminderSettings = latestSettings,
                    schedules = scheduleMap.values.toList(),
                    hasForeignWorkspaceData = hasForeignWorkspaceData,
                    hasOwnCloudData = hasOwnCloudData,
                    isBootstrapAdmin = isBootstrapAdmin,
                    schedulesQueryVerified = scheduleQuerySucceeded
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "workspace_pull/$uid")
            Result.failure(e)
        }
    }

    suspend fun pushVillage(
        village: Village,
        allStaff: List<StaffAccount>,
        skipIfExistsOnCloud: Boolean = false
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Belum login Google."))
        val docId = villageDocId(uid, village.code)
        val path = "$COL_VILLAGES/$docId"
        val villageModinEmail = allStaff.firstOrNull {
            it.resolvedRole() == UserRole.MODIN &&
                it.villageId == village.code &&
                it.googleEmail.isNotBlank()
        }?.googleEmail?.trim()?.lowercase(Locale.ROOT).orEmpty().take(150)

        val readerEmails = collectWorkspaceReaderEmails(allStaff, limit = MAX_TEAM_EMAILS)

        return try {
            val docRef = db.collection(COL_VILLAGES).document(docId)
            val exists = docRef.get().await().exists()
            if (exists && skipIfExistsOnCloud) {
                return Result.success(Unit)
            }
            if (exists) {
                val updateMap = mapOf<String, Any?>(
                    "name" to village.name.trim().take(80).ifBlank { "Desa ${village.code}" },
                    "modinName" to village.modinName.trim().take(100),
                    "modinEmail" to villageModinEmail,
                    "modinPhone" to village.modinPhone.trim().take(30),
                    "allowedReaderEmails" to readerEmails,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updateMap).await()
            } else {
                val createMap = mapOf<String, Any?>(
                    "name" to village.name.trim().take(80).ifBlank { "Desa ${village.code}" },
                    "code" to village.code.trim().lowercase(Locale.ROOT).take(64),
                    "modinName" to village.modinName.trim().take(100),
                    "modinEmail" to villageModinEmail,
                    "modinPhone" to village.modinPhone.trim().take(30),
                    "allowedReaderEmails" to readerEmails,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushStaffAccount(
        account: StaffAccount,
        allStaff: List<StaffAccount> = emptyList(),
        skipIfExistsOnCloud: Boolean = false
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Belum login Google."))
        val docId = staffDocId(uid, account.id)
        val path = "$COL_STAFF/$docId"
        val cleanEmail = account.googleEmail.trim().lowercase(Locale.ROOT).take(150)
        val readerEmails = collectWorkspaceReaderEmails(
            allStaff = if (allStaff.isNotEmpty()) allStaff else listOf(account),
            limit = MAX_TEAM_EMAILS
        )

        return try {
            val docRef = db.collection(COL_STAFF).document(docId)
            val exists = docRef.get().await().exists()
            if (exists && skipIfExistsOnCloud) {
                remoteStaffDocIdByLocalId[account.id] = docId
                remoteStaffOwnerByLocalId[account.id] = uid
                return Result.success(Unit)
            }
            if (exists) {
                val updateMap = mapOf<String, Any?>(
                    "username" to account.username.trim().lowercase(Locale.ROOT).take(50),
                    "passwordHash" to account.passwordHash,
                    "passwordSalt" to account.passwordSalt,
                    "officerName" to account.officerName.trim().take(100),
                    "whatsappNumber" to account.whatsappNumber.trim().take(30),
                    "googleEmail" to cleanEmail,
                    "active" to account.active,
                    "waliHakimAuthorized" to (account.resolvedRole() == UserRole.PENGHULU && account.isWaliHakim),
                    "allowedReaderEmails" to readerEmails,
                    "villageId" to account.villageId.trim().take(64),
                    "villageName" to account.villageName.trim().take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updateMap).await()
            } else {
                val createMap = mapOf<String, Any?>(
                    "localId" to sanitizeDocId(account.id).take(80),
                    "username" to account.username.trim().lowercase(Locale.ROOT).take(50),
                    "passwordHash" to account.passwordHash,
                    "passwordSalt" to account.passwordSalt,
                    "role" to account.resolvedRole().code,
                    "villageId" to account.villageId.trim().take(64),
                    "villageName" to account.villageName.trim().take(80),
                    "officerName" to account.officerName.trim().take(100),
                    "whatsappNumber" to account.whatsappNumber.trim().take(30),
                    "googleEmail" to cleanEmail,
                    "active" to account.active,
                    "waliHakimAuthorized" to (account.resolvedRole() == UserRole.PENGHULU && account.isWaliHakim),
                    "allowedReaderEmails" to readerEmails,
                    "ownerUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createMap).await()
            }
            remoteStaffDocIdByLocalId[account.id] = docId
            remoteStaffOwnerByLocalId[account.id] = uid
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOwnStaffProfileInCloud(account: StaffAccount): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Belum login Google."))
        val mappedDocId = remoteStaffDocIdByLocalId[account.id] ?: staffDocId(uid, account.id)
        val mappedOwner = remoteStaffOwnerByLocalId[account.id] ?: uid
        val path = "$COL_STAFF/$mappedDocId"

        return try {
            val docRef = db.collection(COL_STAFF).document(mappedDocId)
            val exists = docRef.get().await().exists()
            if (!exists) {
                return if (mappedOwner == uid) {
                    pushStaffAccount(account)
                } else {
                    Result.success(Unit)
                }
            }
            val updateMap = mapOf<String, Any?>(
                "username" to account.username.trim().lowercase(Locale.ROOT).take(50),
                "passwordHash" to account.passwordHash,
                "passwordSalt" to account.passwordSalt,
                "officerName" to account.officerName.trim().take(100),
                "whatsappNumber" to account.whatsappNumber.trim().take(30),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStaffAccount(localId: String): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Belum login Google."))
        val docId = staffDocId(uid, localId)
        val path = "$COL_STAFF/$docId"
        return try {
            db.collection(COL_STAFF).document(docId).delete().await()
            remoteStaffDocIdByLocalId.remove(localId)
            remoteStaffOwnerByLocalId.remove(localId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun pushReminderSettings(
        settings: ReminderSettings,
        allStaff: List<StaffAccount>,
        skipIfExistsOnCloud: Boolean = false
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Belum login Google."))
        val docId = settingsDocId(uid)
        val path = "$COL_SETTINGS/$docId"
        val readerEmails = collectWorkspaceReaderEmails(allStaff, limit = MAX_TEAM_EMAILS)

        val cleanTemplate = settings.whatsappTemplate.trim().ifBlank { ReminderSettings.DEFAULT_WA_TEMPLATE }.take(800)
        val cleanPenghuluTemplate = settings.whatsappPenghuluTemplate.trim()
            .ifBlank { ReminderSettings.DEFAULT_WA_PENGHULU_TEMPLATE }.take(800)
        val cleanTime = settings.reminderTime.trim().takeIf { Regex("^[0-9]{2}:[0-9]{2}$").matches(it) } ?: "07:00"

        return try {
            val docRef = db.collection(COL_SETTINGS).document(docId)
            val exists = docRef.get().await().exists()
            if (exists && skipIfExistsOnCloud) {
                return Result.success(Unit)
            }
            val commonFields = mapOf<String, Any?>(
                "autoPhoneNotifEnabled" to settings.autoPhoneNotifEnabled,
                "whatsappReminderEnabled" to settings.whatsappReminderEnabled,
                "remindOnWeddingDay" to settings.remindOnWeddingDay,
                "remindOneDayBefore" to settings.remindOneDayBefore,
                "remindThreeDaysBefore" to settings.remindThreeDaysBefore,
                "reminderTime" to cleanTime,
                "adminWhatsappNumber" to settings.adminWhatsappNumber.trim().take(30),
                "adminWhatsappApp" to WhatsAppAppPreference.fromCode(settings.adminWhatsappApp).code,
                "whatsappTemplate" to cleanTemplate,
                "whatsappPenghuluTemplate" to cleanPenghuluTemplate,
                "headOfKuaTitle" to settings.headOfKuaTitle.trim().ifBlank { ReminderSettings.DEFAULT_HEAD_OF_KUA_TITLE }.take(100),
                "headOfKuaName" to settings.headOfKuaName.trim().take(120),
                "headOfKuaNip" to settings.headOfKuaNip.trim().take(40),
                "defaultWaliHakimAccountId" to settings.defaultWaliHakimAccountId.trim().take(80),
                "defaultWaliHakimName" to settings.defaultWaliHakimName.trim().take(120),
                "updatedByName" to settings.updatedByName.trim().take(100),
                "allowedReaderEmails" to readerEmails,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            if (exists) {
                docRef.update(commonFields).await()
            } else {
                val createFields = commonFields + mapOf(
                    "ownerUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushSchedule(
        schedule: MarriageSchedule,
        village: Village?,
        allStaff: List<StaffAccount>
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Belum login Google."))
        val docId = scheduleDocId(schedule.id)
        val path = "$COL_SCHEDULES/$docId"
        val cleanVillageCode = sanitizeDocId(
            schedule.villageId.trim().lowercase(Locale.ROOT).ifBlank { "donorojo" }
        ).take(64)
        val parentVillageDocId = villageDocId(uid, cleanVillageCode)

        // Ensure parent village document exists in Firestore so rules exists()/get() check passes.
        val resolvedVillageForParent = village?.copy(code = cleanVillageCode) ?: Village(
            id = cleanVillageCode,
            code = cleanVillageCode,
            name = schedule.villageName.trim().ifBlank { "Desa $cleanVillageCode" },
            modinName = schedule.modinName.trim(),
            modinPhone = ""
        )
        val villageRef = db.collection(COL_VILLAGES).document(parentVillageDocId)
        val villageExists = try {
            villageRef.get().await().exists()
        } catch (_: Exception) {
            false
        }
        if (!villageExists) {
            pushVillage(resolvedVillageForParent, allStaff)
        }

        val memberEmails = collectScheduleMemberEmails(schedule, allStaff)
        val cleanChecklistCodes = schedule.resolvedChecklist()
            .serialize()
            .replace(Regex("[^A-Z0-9_,]"), "")
            .take(120)

        return try {
            val docRef = db.collection(COL_SCHEDULES).document(docId)
            val snapshot = docRef.get().await()
            val exists = snapshot.exists()
            val existingCreatorUid = readString(snapshot, "createdByUid")
            val isBootstrapAdmin = currentVerifiedEmailLower() == BOOTSTRAP_ADMIN_EMAIL
            if (exists && existingCreatorUid.isNotBlank() && existingCreatorUid != uid && !isBootstrapAdmin) {
                return Result.success(Unit)
            }
            val existingVillageDocId = readString(snapshot, "villageDocId").trim()
            val existingVillageDocValid = existingVillageDocId.isNotBlank() && try {
                db.collection(COL_VILLAGES).document(existingVillageDocId).get().await().exists()
            } catch (_: Exception) {
                false
            }
            val resolvedVillageDocId = if (existingVillageDocValid) existingVillageDocId else parentVillageDocId

            val safeRegNum = schedule.registrationNumber.trim()
                .ifBlank { docId.take(12) }
                .let { if (it.length < 3) it.padEnd(3, '0') else it }
                .take(40)
            val safeGroomName = schedule.groomName.trim()
                .ifBlank { "Calon Suami" }
                .let { if (it.length < 2) "$it." else it }
                .take(100)
            val safeBrideName = schedule.brideName.trim()
                .ifBlank { "Calon Istri" }
                .let { if (it.length < 2) "$it." else it }
                .take(100)
            val safeVillageName = schedule.villageName.trim()
                .ifBlank { resolvedVillageForParent.name }
                .let { if (it.length < 2) "Desa Donorojo" else it }
                .take(80)
            val safeWeddingDate = schedule.weddingDate.trim()
                .takeIf { Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(it) }
                ?: todayIsoDate()
            val safeWeddingTime = schedule.weddingTime.trim()
                .takeIf { Regex("^[0-9]{2}:[0-9]{2}$").matches(it) }
                ?: "09:00"
            val safeLocationAddress = schedule.locationAddress.trim()
                .ifBlank { "KUA Donorojo" }
                .let { if (it.length < 2) "KUA Donorojo" else it }
                .take(250)

            val commonFields = mapOf<String, Any?>(
                "registrationNumber" to safeRegNum,
                "groomName" to safeGroomName,
                "groomNik" to schedule.groomNik.trim().take(20),
                "groomBin" to schedule.groomBin.trim().take(100),
                "groomAddress" to schedule.groomAddress.trim().take(250),
                "groomFatherAddress" to schedule.groomFatherAddress.trim().take(250),
                "groomWhatsapp" to schedule.groomWhatsapp.trim().take(30),
                "brideName" to safeBrideName,
                "brideNik" to schedule.brideNik.trim().take(20),
                "brideBinti" to schedule.brideBinti.trim().take(100),
                "brideAddress" to schedule.brideAddress.trim().take(250),
                "brideFatherAddress" to schedule.brideFatherAddress.trim().take(250),
                "brideWhatsapp" to schedule.brideWhatsapp.trim().take(30),
                "catinWhatsapp" to schedule.catinWhatsapp.trim().take(30),
                "villageDocId" to resolvedVillageDocId,
                "villageId" to cleanVillageCode,
                "villageName" to safeVillageName,
                "modinAccountId" to schedule.modinAccountId.trim().take(80),
                "modinName" to schedule.modinName.trim().take(100),
                "weddingDate" to safeWeddingDate,
                "weddingTime" to safeWeddingTime,
                "locationType" to schedule.resolvedLocationType().code,
                "locationAddress" to safeLocationAddress,
                "penghuluAccountId" to schedule.penghuluAccountId.trim().take(80),
                "penghuluName" to schedule.penghuluName.trim().take(100),
                "waliStatus" to schedule.resolvedWaliStatus().code,
                "waliRelationship" to schedule.waliRelationship.trim().take(120),
                "waliName" to schedule.waliName.trim().take(120),
                "waliBin" to schedule.waliBin.trim().take(100),
                "waliNik" to schedule.waliNik.trim().take(20),
                "waliAddress" to schedule.waliAddress.trim().take(250),
                "waliHakimAccountId" to schedule.waliHakimAccountId.trim().take(80),
                "waliHakimReason" to schedule.waliHakimReason.trim().take(250),
                "validationStatus" to schedule.resolvedStatus().code,
                "documentsComplete" to schedule.documentsComplete,
                "documentChecklistCodes" to cleanChecklistCodes,
                "verificationNote" to schedule.verificationNote.trim().take(500),
                "verifiedByName" to schedule.verifiedByName.trim().take(100),
                "allowedMemberEmails" to memberEmails,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            if (exists) {
                docRef.update(commonFields).await()
            } else {
                val createFields = commonFields + mapOf(
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushScheduleVerification(
        scheduleId: String,
        newStatus: ValidationStatus,
        documentsComplete: Boolean,
        checklistCodes: String,
        verificationNote: String,
        verifiedByName: String
    ): Result<Unit> {
        if (currentUid() == null) return Result.failure(IllegalStateException("Belum login Google."))
        val docId = scheduleDocId(scheduleId)
        val path = "$COL_SCHEDULES/$docId"

        return try {
            val docRef = db.collection(COL_SCHEDULES).document(docId)
            val exists = docRef.get().await().exists()
            if (!exists) return Result.success(Unit)
            val updateMap = mapOf<String, Any?>(
                "validationStatus" to newStatus.code,
                "documentsComplete" to documentsComplete,
                "documentChecklistCodes" to checklistCodes.take(120),
                "verificationNote" to verificationNote.trim().take(500),
                "verifiedByName" to verifiedByName.trim().take(100),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSchedule(scheduleId: String): Result<Unit> {
        if (currentUid() == null) return Result.failure(IllegalStateException("Belum login Google."))
        val docId = scheduleDocId(scheduleId)
        val path = "$COL_SCHEDULES/$docId"
        return try {
            db.collection(COL_SCHEDULES).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncAllLocalToCloud(
        villages: List<Village>,
        staffAccounts: List<StaffAccount>,
        settings: ReminderSettings,
        schedules: List<MarriageSchedule>,
        seedTimestampThreshold: Long = 1L,
        skipSeedCreationForInvitedDevice: Boolean = false,
        forceRefreshCloudDocs: Boolean = false
    ): Result<Int> {
        if (currentUid() == null) return Result.failure(IllegalStateException("Belum login Google."))
        if (skipSeedCreationForInvitedDevice) {
            // Invited Penghulu/Modin device reads Admin KUA's workspace; do NOT create duplicate seed docs under officer UID.
            upsertUserProfile()
            return Result.success(schedules.size)
        }
        var failure: Throwable? = null
        upsertUserProfile()

        val villagesByCode = villages.associateBy { it.code }
        villages.forEach { v ->
            val r = pushVillage(
                village = v,
                allStaff = staffAccounts,
                skipIfExistsOnCloud = !forceRefreshCloudDocs && v.updatedAt <= seedTimestampThreshold
            )
            if (r.isFailure && failure == null) failure = r.exceptionOrNull()
        }
        staffAccounts.forEach { account ->
            val r = pushStaffAccount(
                account = account,
                allStaff = staffAccounts,
                skipIfExistsOnCloud = !forceRefreshCloudDocs && account.updatedAt <= seedTimestampThreshold
            )
            if (r.isFailure && failure == null) failure = r.exceptionOrNull()
        }
        val settingsResult = pushReminderSettings(
            settings = settings,
            allStaff = staffAccounts,
            skipIfExistsOnCloud = !forceRefreshCloudDocs && settings.updatedAt <= seedTimestampThreshold
        )
        if (settingsResult.isFailure && failure == null) failure = settingsResult.exceptionOrNull()

        var pushedSchedules = 0
        var failedSchedules = 0
        var firstScheduleError: Throwable? = null
        schedules.forEach { schedule ->
            val r = pushSchedule(schedule, villagesByCode[schedule.villageId], staffAccounts)
            if (r.isSuccess) {
                pushedSchedules++
            } else {
                failedSchedules++
                if (firstScheduleError == null) firstScheduleError = r.exceptionOrNull()
                if (failure == null) failure = r.exceptionOrNull()
            }
        }

        return when {
            failedSchedules > 0 -> Result.failure(
                IllegalStateException(
                    "$pushedSchedules dari ${schedules.size} jadwal tersinkron ($failedSchedules gagal dikirim ke Cloud: ${firstScheduleError?.localizedMessage ?: "cek koneksi/izin"})."
                )
            )
            failure != null && pushedSchedules == 0 && schedules.isNotEmpty() -> Result.failure(failure!!)
            else -> Result.success(pushedSchedules)
        }
    }

    private fun collectWorkspaceReaderEmails(
        allStaff: List<StaffAccount>,
        limit: Int
    ): List<String> {
        val collected = linkedSetOf<String>()
        currentVerifiedEmailLower()?.takeIf { it.contains("@") && it.length in 3..150 }?.let {
            collected.add(it)
        }
        allStaff.forEach { account ->
            val email = account.googleEmail.trim().lowercase(Locale.ROOT)
            if (email.contains("@") && email.length in 3..150) {
                collected.add(email)
            }
        }
        return collected.take(limit)
    }

    private fun collectScheduleMemberEmails(
        schedule: MarriageSchedule,
        allStaff: List<StaffAccount>
    ): List<String> {
        val matched = linkedSetOf<String>()
        currentVerifiedEmailLower()?.takeIf { it.contains("@") && it.length in 3..150 }?.let {
            matched.add(it)
        }
        allStaff.forEach { account ->
            val email = account.googleEmail.trim().lowercase(Locale.ROOT)
            if (!email.contains("@") || email.length !in 3..150) return@forEach
            val isRelevant = when (account.resolvedRole()) {
                // Admin KUA & all Penghulu KUA see full KUA schedules & monthly Penghulu recap charts
                UserRole.ADMIN -> true
                UserRole.PENGHULU -> true
                UserRole.MODIN -> (schedule.modinAccountId.isNotBlank() && account.id == schedule.modinAccountId) ||
                    (schedule.villageId.isNotBlank() && account.villageId.equals(schedule.villageId, ignoreCase = true)) ||
                    (schedule.modinName.isNotBlank() && account.officerName.equals(schedule.modinName, ignoreCase = true))
            }
            if (isRelevant) matched.add(email)
        }
        return matched.take(MAX_TEAM_EMAILS)
    }

    private fun readString(doc: DocumentSnapshot, field: String): String {
        val raw = runCatching { doc.get(field) }.getOrNull() ?: return ""
        return when (raw) {
            is String -> raw
            is Number, is Boolean -> raw.toString()
            else -> ""
        }
    }

    private fun readBoolean(doc: DocumentSnapshot, field: String, default: Boolean): Boolean {
        val raw = runCatching { doc.get(field) }.getOrNull() ?: return default
        return when (raw) {
            is Boolean -> raw
            is String -> raw.equals("true", ignoreCase = true) || raw == "1"
            is Number -> raw.toInt() != 0
            else -> default
        }
    }

    private fun readTimestampMillis(doc: DocumentSnapshot, field: String): Long {
        val ts = runCatching {
            doc.getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrNull()
        if (ts != null) return ts.toDate().time
        val raw = runCatching { doc.get(field) }.getOrNull()
        return when (raw) {
            is Number -> raw.toLong()
            is java.util.Date -> raw.time
            else -> System.currentTimeMillis()
        }
    }

    private fun parseVillage(doc: DocumentSnapshot): Village? {
        val code = readString(doc, "code").trim()
        val name = readString(doc, "name").trim()
        if (code.isBlank() || name.isBlank()) return null
        return Village(
            id = code,
            name = name,
            code = code,
            modinName = readString(doc, "modinName"),
            modinPhone = readString(doc, "modinPhone"),
            updatedAt = readTimestampMillis(doc, "updatedAt")
        )
    }

    private fun parseStaffRecord(doc: DocumentSnapshot): RemoteStaffRecord? {
        val localId = readString(doc, "localId").trim()
        val username = readString(doc, "username").trim()
        val passwordHash = readString(doc, "passwordHash")
        val passwordSalt = readString(doc, "passwordSalt")
        if (localId.isBlank() || username.isBlank() || passwordHash.length != 64) return null
        val ownerUid = readString(doc, "ownerUid")
        val account = StaffAccount(
            id = localId,
            username = username,
            passwordHash = passwordHash,
            passwordSalt = passwordSalt,
            role = readString(doc, "role").ifBlank { UserRole.MODIN.code },
            villageId = readString(doc, "villageId"),
            villageName = readString(doc, "villageName"),
            officerName = readString(doc, "officerName"),
            whatsappNumber = readString(doc, "whatsappNumber"),
            googleEmail = readString(doc, "googleEmail"),
            active = readBoolean(doc, "active", true),
            isWaliHakim = readBoolean(doc, "waliHakimAuthorized", false),
            createdAt = readTimestampMillis(doc, "createdAt"),
            updatedAt = readTimestampMillis(doc, "updatedAt")
        )
        return RemoteStaffRecord(docId = doc.id, ownerUid = ownerUid, account = account)
    }

    private fun parseReminderSettings(doc: DocumentSnapshot): ReminderSettings {
        return ReminderSettings(
            id = ReminderSettings.GLOBAL_DOC_ID,
            autoPhoneNotifEnabled = readBoolean(doc, "autoPhoneNotifEnabled", true),
            whatsappReminderEnabled = readBoolean(doc, "whatsappReminderEnabled", true),
            remindOnWeddingDay = readBoolean(doc, "remindOnWeddingDay", true),
            remindOneDayBefore = readBoolean(doc, "remindOneDayBefore", true),
            remindThreeDaysBefore = readBoolean(doc, "remindThreeDaysBefore", false),
            reminderTime = readString(doc, "reminderTime").ifBlank { "07:00" },
            adminWhatsappNumber = readString(doc, "adminWhatsappNumber"),
            adminWhatsappApp = readString(doc, "adminWhatsappApp").ifBlank { WhatsAppAppPreference.AUTO.code },
            whatsappTemplate = readString(doc, "whatsappTemplate")
                .ifBlank { ReminderSettings.DEFAULT_WA_TEMPLATE },
            whatsappPenghuluTemplate = readString(doc, "whatsappPenghuluTemplate")
                .ifBlank { ReminderSettings.DEFAULT_WA_PENGHULU_TEMPLATE },
            headOfKuaTitle = readString(doc, "headOfKuaTitle")
                .ifBlank { ReminderSettings.DEFAULT_HEAD_OF_KUA_TITLE },
            headOfKuaName = readString(doc, "headOfKuaName"),
            headOfKuaNip = readString(doc, "headOfKuaNip"),
            defaultWaliHakimAccountId = readString(doc, "defaultWaliHakimAccountId"),
            defaultWaliHakimName = readString(doc, "defaultWaliHakimName"),
            updatedByName = readString(doc, "updatedByName"),
            updatedAt = readTimestampMillis(doc, "updatedAt")
        )
    }

    private fun parseSchedule(doc: DocumentSnapshot): MarriageSchedule? {
        if (!doc.exists() || doc.data.isNullOrEmpty()) return null
        val groomName = readString(doc, "groomName").trim()
        val brideName = readString(doc, "brideName").trim()
        if (groomName.isBlank() && brideName.isBlank()) return null
        val regNum = readString(doc, "registrationNumber").trim()
            .takeIf { it.isNotBlank() }
            ?: doc.id.take(20)

        return MarriageSchedule(
            id = doc.id,
            registrationNumber = regNum,
            groomName = groomName.ifBlank { "-" },
            groomNik = readString(doc, "groomNik"),
            groomBin = readString(doc, "groomBin"),
            groomAddress = readString(doc, "groomAddress"),
            groomFatherAddress = readString(doc, "groomFatherAddress"),
            groomWhatsapp = readString(doc, "groomWhatsapp"),
            brideName = brideName.ifBlank { "-" },
            brideNik = readString(doc, "brideNik"),
            brideBinti = readString(doc, "brideBinti"),
            brideAddress = readString(doc, "brideAddress"),
            brideFatherAddress = readString(doc, "brideFatherAddress"),
            brideWhatsapp = readString(doc, "brideWhatsapp"),
            catinWhatsapp = readString(doc, "catinWhatsapp"),
            villageId = readString(doc, "villageId"),
            villageName = readString(doc, "villageName"),
            modinAccountId = readString(doc, "modinAccountId"),
            modinName = readString(doc, "modinName"),
            weddingDate = readString(doc, "weddingDate"),
            weddingTime = readString(doc, "weddingTime"),
            locationType = readString(doc, "locationType").ifBlank { LocationType.KUA.code },
            locationAddress = readString(doc, "locationAddress"),
            penghuluAccountId = readString(doc, "penghuluAccountId"),
            penghuluName = readString(doc, "penghuluName"),
            waliStatus = readString(doc, "waliStatus").ifBlank { WaliStatus.WALI_NASAB.code },
            waliRelationship = readString(doc, "waliRelationship"),
            waliName = readString(doc, "waliName"),
            waliBin = readString(doc, "waliBin"),
            waliNik = readString(doc, "waliNik"),
            waliAddress = readString(doc, "waliAddress"),
            waliHakimAccountId = readString(doc, "waliHakimAccountId"),
            waliHakimReason = readString(doc, "waliHakimReason"),
            validationStatus = readString(doc, "validationStatus").ifBlank { ValidationStatus.MENUNGGU.code },
            documentsComplete = readBoolean(doc, "documentsComplete", false),
            documentChecklistCodes = readString(doc, "documentChecklistCodes"),
            verificationNote = readString(doc, "verificationNote"),
            verifiedByName = readString(doc, "verifiedByName"),
            createdAt = readTimestampMillis(doc, "createdAt"),
            updatedAt = readTimestampMillis(doc, "updatedAt")
        )
    }

    private companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "minhashaf02@gmail.com"
        const val MAX_TEAM_EMAILS = 60
        const val COL_USERS = "users"
        const val COL_VILLAGES = "villages"
        const val COL_STAFF = "staff_accounts"
        const val COL_SETTINGS = "reminder_settings"
        const val COL_SCHEDULES = "marriage_schedules"
    }
}
