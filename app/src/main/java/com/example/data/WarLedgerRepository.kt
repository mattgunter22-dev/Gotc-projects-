package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.GotBattleEngine
import com.example.domain.UsernameValidator
import com.example.model.AccessAccount
import com.example.model.AccessRole
import com.example.model.AccessStatus
import com.example.model.AccountStatusMirror
import com.example.model.ActivityCheck
import com.example.model.ActivityCheckStatus
import com.example.model.ActivityTimeSlot
import com.example.model.ExtendedCombatKeys
import com.example.model.InviteType
import com.example.model.MainTroop
import com.example.model.PlayerStatProfile
import com.example.model.StatHistoryEntry
import com.example.model.Team
import com.example.model.TeamDiscordBotConfig
import com.example.model.TeamInvite
import com.example.model.UserAccessRecord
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.SecureRandom

class WarLedgerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val ADMIN_EMAIL = "mattgunter22@gmail.com"
        const val ADMIN_ROOT_MAIN = "admin_root"

        fun isAdminUser(email: String?): Boolean =
            email?.trim()?.equals(ADMIN_EMAIL, ignoreCase = true) == true
    }

    private val random = SecureRandom()

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    // --- ACCESS CONTROL & ADMIN OBSERVERS ---

    fun observeUserAccess(uid: String): Flow<UserAccessRecord?> = flow {
        require(uid.isNotBlank())
        val path = "userAccess/$uid"
        emitAll(
            db.collection("userAccess")
                .document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserAccessRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMainAccountStatus(parentMainUsername: String): Flow<AccountStatusMirror?> = flow {
        if (parentMainUsername.isBlank() || parentMainUsername == ADMIN_ROOT_MAIN) {
            emit(AccountStatusMirror(mainUsername = ADMIN_ROOT_MAIN, status = AccessStatus.ACTIVE.name))
            return@flow
        }
        val path = "accountStatus/$parentMainUsername"
        emitAll(
            db.collection("accountStatus")
                .document(parentMainUsername)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(AccountStatusMirror::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllAccessAccounts(): Flow<List<AccessAccount>> = flow {
        val uid = requireUserId()
        val path = "accessAccounts"
        emitAll(
            db.collection("accessAccounts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AccessAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<AccessAccount> { it.parentMainUsername }
                                .thenBy { if (it.isMainAccount()) 0 else 1 }
                                .thenBy { it.username }
                        )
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

    // --- ADMIN OPERATIONS (CREATE MAIN ACCOUNT, SUSPEND/REINSTATE/REVOKE, RESET PASSWORD) ---

    suspend fun adminCreateMainAccount(
        rawUsername: String,
        password: String,
        displayLabel: String,
        note: String
    ): Result<AccessAccount> {
        val valid = when (val v = UsernameValidator.validateUsername(rawUsername)) {
            is UsernameValidator.ValidationResult.Invalid -> return Result.failure(IllegalArgumentException(v.reason))
            is UsernameValidator.ValidationResult.Valid -> v.normalized
        }
        UsernameValidator.validatePassword(password)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        val cleanLabel = displayLabel.trim().ifBlank { valid }.take(60)
        val cleanNote = note.trim().take(120)

        val path = "accessAccounts/$valid"
        return try {
            requireUserId()
            val existing = db.collection("accessAccounts").document(valid).get().await()
            if (existing.exists()) {
                return Result.failure(IllegalArgumentException("Username '$valid' is already taken."))
            }

            val claimTokenId = withContext(Dispatchers.Default) {
                UsernameValidator.computeClaimToken(valid, password)
            }

            val accountPayload = mapOf(
                "username" to valid,
                "parentMainUsername" to valid,
                "displayLabel" to cleanLabel,
                "role" to AccessRole.MAIN_LEADER.name,
                "status" to AccessStatus.ACTIVE.name,
                "claimTokenId" to claimTokenId,
                "boundUid" to "",
                "boundEmail" to "",
                "note" to cleanNote,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val claimPayload = mapOf(
                "username" to valid,
                "parentMainUsername" to valid,
                "role" to AccessRole.MAIN_LEADER.name,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val statusPayload = mapOf(
                "mainUsername" to valid,
                "status" to AccessStatus.ACTIVE.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(db.collection("accessAccounts").document(valid), accountPayload)
            batch.set(db.collection("accessClaims").document(claimTokenId), claimPayload)
            batch.set(db.collection("accountStatus").document(valid), statusPayload)
            batch.commit().await()

            Result.success(
                AccessAccount(
                    id = valid,
                    username = valid,
                    parentMainUsername = valid,
                    displayLabel = cleanLabel,
                    role = AccessRole.MAIN_LEADER.name,
                    status = AccessStatus.ACTIVE.name,
                    claimTokenId = claimTokenId,
                    note = cleanNote
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSetAccountStatus(
        account: AccessAccount,
        newStatus: AccessStatus
    ): Result<Unit> {
        val path = "accessAccounts/${account.username}"
        return try {
            requireUserId()
            val batch = db.batch()
            val accountRef = db.collection("accessAccounts").document(account.username)
            val isRevoked = newStatus == AccessStatus.REVOKED

            val accountUpdates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isRevoked) {
                accountUpdates["boundUid"] = ""
                accountUpdates["boundEmail"] = ""
            }
            batch.update(accountRef, accountUpdates)

            // If this is a Main Account, update the status mirror so EVERY attached War Leader & Submitter
            // immediately sees the cascading suspend/revoke or reinstate in real time!
            if (account.isMainAccount()) {
                batch.set(
                    db.collection("accountStatus").document(account.username),
                    mapOf(
                        "mainUsername" to account.username,
                        "status" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (account.claimTokenId.isNotBlank()) {
                val claimRef = db.collection("accessClaims").document(account.claimTokenId)
                if (isRevoked) {
                    batch.delete(claimRef)
                } else {
                    batch.set(
                        claimRef,
                        mapOf(
                            "username" to account.username,
                            "parentMainUsername" to account.parentMainUsername,
                            "role" to account.role,
                            "active" to (newStatus == AccessStatus.ACTIVE),
                            "createdAt" to (account.createdAt ?: FieldValue.serverTimestamp())
                        )
                    )
                }
            }

            if (account.boundUid.isNotBlank()) {
                batch.set(
                    db.collection("userAccess").document(account.boundUid),
                    mapOf(
                        "uid" to account.boundUid,
                        "username" to account.username,
                        "parentMainUsername" to account.parentMainUsername,
                        "displayLabel" to account.displayLabel,
                        "role" to account.role,
                        "status" to newStatus.name,
                        "claimTokenId" to account.claimTokenId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminResetPassword(
        account: AccessAccount,
        newPassword: String,
        unbindDevice: Boolean
    ): Result<Unit> {
        UsernameValidator.validatePassword(newPassword)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        val path = "accessAccounts/${account.username}"
        return try {
            requireUserId()
            val newToken = withContext(Dispatchers.Default) {
                UsernameValidator.computeClaimToken(account.username, newPassword)
            }
            val batch = db.batch()
            if (account.claimTokenId.isNotBlank() && account.claimTokenId != newToken) {
                batch.delete(db.collection("accessClaims").document(account.claimTokenId))
            }
            batch.set(
                db.collection("accessClaims").document(newToken),
                mapOf(
                    "username" to account.username,
                    "parentMainUsername" to account.parentMainUsername,
                    "role" to account.role,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val updates = mutableMapOf<String, Any>(
                "claimTokenId" to newToken,
                "status" to AccessStatus.ACTIVE.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (unbindDevice) {
                updates["boundUid"] = ""
                updates["boundEmail"] = ""
            }
            batch.update(db.collection("accessAccounts").document(account.username), updates)
            if (account.isMainAccount()) {
                batch.set(
                    db.collection("accountStatus").document(account.username),
                    mapOf(
                        "mainUsername" to account.username,
                        "status" to AccessStatus.ACTIVE.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (unbindDevice && account.boundUid.isNotBlank()) {
                batch.delete(db.collection("userAccess").document(account.boundUid))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- USER UNLOCK FLOWS (MAIN / RETURNING LOGIN, CODE 1 WAR LEADER, CODE 2 SUBMITTER) ---

    suspend fun unlockWithCredentials(
        rawUsername: String,
        password: String,
        userEmail: String
    ): Result<Unit> {
        val username = UsernameValidator.normalize(rawUsername)
        if (username.length < 3 || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter both username and password."))
        }

        val path = "accessClaims"
        return try {
            val uid = requireUserId()
            val token = withContext(Dispatchers.Default) {
                UsernameValidator.computeClaimToken(username, password)
            }
            val claimSnap = db.collection("accessClaims").document(token).get().await()
            if (!claimSnap.exists()) {
                return Result.failure(IllegalArgumentException("Invalid username or password."))
            }
            val claimUsername = claimSnap.getString("username").orEmpty()
            val parentMain = claimSnap.getString("parentMainUsername").orEmpty()
            val role = claimSnap.getString("role").orEmpty()
            val active = claimSnap.getBoolean("active") ?: false
            if (claimUsername != username || !active) {
                return Result.failure(IllegalStateException("This account is suspended or revoked."))
            }

            if (parentMain != ADMIN_ROOT_MAIN) {
                val statusSnap = db.collection("accountStatus").document(parentMain).get().await()
                val parentStatus = statusSnap.getString("status") ?: AccessStatus.ACTIVE.name
                if (parentStatus != AccessStatus.ACTIVE.name) {
                    return Result.failure(IllegalStateException("Main account '$parentMain' is currently $parentStatus."))
                }
            }

            val batch = db.batch()
            batch.set(
                db.collection("userAccess").document(uid),
                mapOf(
                    "uid" to uid,
                    "username" to username,
                    "parentMainUsername" to parentMain,
                    "displayLabel" to username,
                    "role" to role,
                    "status" to AccessStatus.ACTIVE.name,
                    "claimTokenId" to token,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("accessAccounts").document(username),
                mapOf(
                    "boundUid" to uid,
                    "boundEmail" to userEmail.take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(
                IllegalStateException(
                    "Could not sign in. Check your username/password or confirm your account isn't bound to another device or suspended."
                )
            )
        }
    }

    /**
     * Code 1 (War Leader) onboarding:
     * Validates appropriate username (no profanity/sexual references) + own password,
     * attaches the new War Leader account permanently to the team's parentMainUsername,
     * and adds them to team.leaderUids & team.memberUids.
     */
    suspend fun registerWarLeaderWithCode1(
        rawCode: String,
        rawUsername: String,
        password: String,
        displayLabel: String,
        userEmail: String
    ): Result<String> {
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length !in 6..12) {
            return Result.failure(IllegalArgumentException("Enter a valid 6–12 character War Leader Code (Code 1)."))
        }
        val username = when (val v = UsernameValidator.validateUsername(rawUsername)) {
            is UsernameValidator.ValidationResult.Invalid -> return Result.failure(IllegalArgumentException(v.reason))
            is UsernameValidator.ValidationResult.Valid -> v.normalized
        }
        UsernameValidator.validatePassword(password)?.let {
            return Result.failure(IllegalArgumentException(it))
        }

        var path = "teamInvites/$code"
        return try {
            val uid = requireUserId()
            val inviteSnap = db.collection("teamInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No War Room found for Code 1 '$code'."))
            }
            val invite = inviteSnap.toObject(TeamInvite::class.java)
                ?: return Result.failure(IllegalStateException("Invalid invite record."))
            if (invite.inviteTypeEnum() != InviteType.WAR_LEADER) {
                return Result.failure(
                    IllegalArgumentException("That is a Stat Submission Code (Code 2). Use the 'Submit Stats (Code 2)' tab instead.")
                )
            }
            if (invite.parentMainUsername == username) {
                return Result.failure(IllegalArgumentException("Please pick your own personal username."))
            }

            if (invite.parentMainUsername != ADMIN_ROOT_MAIN) {
                val mainStatusSnap = db.collection("accountStatus").document(invite.parentMainUsername).get().await()
                val mainStatus = mainStatusSnap.getString("status") ?: AccessStatus.ACTIVE.name
                if (mainStatus != AccessStatus.ACTIVE.name) {
                    return Result.failure(
                        IllegalStateException("This team's Main Account is currently $mainStatus by Admin.")
                    )
                }
            }

            val token = withContext(Dispatchers.Default) {
                UsernameValidator.computeClaimToken(username, password)
            }
            val cleanLabel = displayLabel.trim().ifBlank { username }.take(60)
            path = "teams/${invite.teamId}"

            val batch = db.batch()
            batch.set(
                db.collection("accessAccounts").document(username),
                mapOf(
                    "username" to username,
                    "parentMainUsername" to invite.parentMainUsername,
                    "displayLabel" to cleanLabel,
                    "role" to AccessRole.WAR_LEADER.name,
                    "status" to AccessStatus.ACTIVE.name,
                    "claimTokenId" to token,
                    "boundUid" to uid,
                    "boundEmail" to userEmail.take(120),
                    "note" to code,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("accessClaims").document(token),
                mapOf(
                    "username" to username,
                    "parentMainUsername" to invite.parentMainUsername,
                    "role" to AccessRole.WAR_LEADER.name,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("userAccess").document(uid),
                mapOf(
                    "uid" to uid,
                    "username" to username,
                    "parentMainUsername" to invite.parentMainUsername,
                    "displayLabel" to cleanLabel,
                    "role" to AccessRole.WAR_LEADER.name,
                    "status" to AccessStatus.ACTIVE.name,
                    "claimTokenId" to token,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("teams").document(invite.teamId),
                mapOf(
                    "leaderUids" to FieldValue.arrayUnion(uid),
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(invite.teamId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(
                IllegalStateException(
                    "Could not register War Leader account. The username may already be taken or the Main Account may be suspended."
                )
            )
        }
    }

    /**
     * Code 2 (Stat Submitter) onboarding:
     * Joins team as a private submitter (memberUids ONLY, never leaderUids), attached to parentMainUsername.
     * Submitted stats go strictly to the team's War Leaders.
     */
    suspend fun joinAsSubmitterWithCode2(
        rawCode: String,
        displayName: String
    ): Result<String> {
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length !in 6..12) {
            return Result.failure(IllegalArgumentException("Enter a valid 6–12 character Stat Submission Code (Code 2)."))
        }

        var path = "teamInvites/$code"
        return try {
            val uid = requireUserId()
            val inviteSnap = db.collection("teamInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No War Room found for Code 2 '$code'."))
            }
            val invite = inviteSnap.toObject(TeamInvite::class.java)
                ?: return Result.failure(IllegalStateException("Invalid invite record."))
            if (invite.inviteTypeEnum() != InviteType.SUBMITTER) {
                return Result.failure(
                    IllegalArgumentException("That is a War Leader Code (Code 1). Use the 'War Leader (Code 1)' tab instead.")
                )
            }

            if (invite.parentMainUsername != ADMIN_ROOT_MAIN) {
                val mainStatusSnap = db.collection("accountStatus").document(invite.parentMainUsername).get().await()
                val mainStatus = mainStatusSnap.getString("status") ?: AccessStatus.ACTIVE.name
                if (mainStatus != AccessStatus.ACTIVE.name) {
                    return Result.failure(
                        IllegalStateException("This team's Main Account is currently $mainStatus by Admin.")
                    )
                }
            }

            val cleanDisplay = displayName.trim().ifBlank { "Player" }.take(60)
            val safeHandle = ("p_" + uid.lowercase().filter { it.isLetterOrDigit() }.take(12)).take(32)
            path = "teams/${invite.teamId}"

            val batch = db.batch()
            batch.set(
                db.collection("userAccess").document(uid),
                mapOf(
                    "uid" to uid,
                    "username" to safeHandle,
                    "parentMainUsername" to invite.parentMainUsername,
                    "displayLabel" to cleanDisplay,
                    "role" to AccessRole.SUBMITTER.name,
                    "status" to AccessStatus.ACTIVE.name,
                    "claimTokenId" to code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("teams").document(invite.teamId),
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(invite.teamId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- WAR ROOM & STAT OBSERVERS ---

    fun observeUserTeams(userId: String): Flow<List<Team>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "teams"
        emitAll(
            db.collection("teams")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Team::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTeamMembers(teamId: String, isLeader: Boolean): Flow<List<PlayerStatProfile>> = flow {
        val uid = requireUserId()
        require(teamId.isNotBlank()) { "Team ID must not be blank" }
        val path = "teams/$teamId/members"
        val baseQuery = db.collection("teams").document(teamId).collection("members")
        // Exact single-field index query parity with Private Leader Vault rules
        val scopedQuery = if (isLeader) {
            baseQuery.whereEqualTo("teamId", teamId)
        } else {
            baseQuery.whereEqualTo("ownerUid", uid)
        }
        emitAll(
            scopedQuery
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PlayerStatProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    fun observeMemberHistory(
        teamId: String,
        memberId: String,
        isLeader: Boolean
    ): Flow<List<StatHistoryEntry>> = flow {
        val uid = requireUserId()
        require(teamId.isNotBlank() && memberId.isNotBlank()) { "Team and member IDs must not be blank" }
        val path = "teams/$teamId/members/$memberId/history"
        val baseQuery = db.collection("teams")
            .document(teamId)
            .collection("members")
            .document(memberId)
            .collection("history")
        val scopedQuery = if (isLeader) {
            baseQuery.whereEqualTo("memberId", memberId)
        } else {
            baseQuery.whereEqualTo("ownerUid", uid)
        }
        emitAll(
            scopedQuery
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StatHistoryEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.recordedAt ?: Timestamp(0, 0) }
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

    // --- WAR ROOM CREATION (GENERATES BOTH CODE 1 & CODE 2) ---

    suspend fun createTeam(
        teamName: String,
        allegianceTag: String,
        leaderDisplayName: String,
        parentMainUsername: String
    ): Result<Team> {
        val cleanName = teamName.trim().take(60)
        val cleanTag = allegianceTag.trim().removeSurrounding("[", "]").uppercase().take(12)
        val cleanLeader = leaderDisplayName.trim().ifBlank { "War Leader" }.take(60)
        val cleanParent = parentMainUsername.trim().ifBlank { ADMIN_ROOT_MAIN }
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter a team name."))
        }

        var path = "teams"
        return try {
            val uid = requireUserId()
            val teamRef = db.collection("teams").document()
            path = teamRef.path

            val leaderCode = generateInviteCode("WL", cleanTag)
            var submitCode = generateInviteCode("SB", cleanTag)
            if (submitCode == leaderCode) submitCode = generateInviteCode("ST", cleanTag)

            val teamPayload = mapOf(
                "name" to cleanName,
                "allegianceTag" to cleanTag,
                "leaderInviteCode" to leaderCode,
                "submitInviteCode" to submitCode,
                "parentMainUsername" to cleanParent,
                "leaderUid" to uid,
                "leaderName" to cleanLeader,
                "leaderUids" to listOf(uid),
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val leaderInvitePayload = mapOf(
                "teamId" to teamRef.id,
                "teamName" to cleanName,
                "allegianceTag" to cleanTag,
                "inviteType" to InviteType.WAR_LEADER.name,
                "parentMainUsername" to cleanParent,
                "leaderUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val submitInvitePayload = mapOf(
                "teamId" to teamRef.id,
                "teamName" to cleanName,
                "allegianceTag" to cleanTag,
                "inviteType" to InviteType.SUBMITTER.name,
                "parentMainUsername" to cleanParent,
                "leaderUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(teamRef, teamPayload)
            batch.set(db.collection("teamInvites").document(leaderCode), leaderInvitePayload)
            batch.set(db.collection("teamInvites").document(submitCode), submitInvitePayload)
            batch.commit().await()

            Result.success(
                Team(
                    id = teamRef.id,
                    name = cleanName,
                    allegianceTag = cleanTag,
                    leaderInviteCode = leaderCode,
                    submitInviteCode = submitCode,
                    parentMainUsername = cleanParent,
                    leaderUid = uid,
                    leaderName = cleanLeader,
                    leaderUids = listOf(uid),
                    memberUids = listOf(uid)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Allows an already-active user to join an additional War Room using either Code 1 or Code 2.
     */
    suspend fun joinTeamByInviteCode(rawCode: String): Result<String> {
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length !in 6..12) {
            return Result.failure(IllegalArgumentException("Codes are 6 to 12 letters/numbers."))
        }

        var path = "teamInvites/$code"
        return try {
            val uid = requireUserId()
            val inviteSnap = db.collection("teamInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No war room found for code $code."))
            }
            val invite = inviteSnap.toObject(TeamInvite::class.java)
                ?: return Result.failure(IllegalStateException("Invalid invite record."))
            val teamId = invite.teamId
            if (teamId.isBlank()) {
                return Result.failure(IllegalStateException("Invite is missing a team reference."))
            }

            path = "teams/$teamId"
            val existingTeam = try {
                db.collection("teams").document(teamId).get().await().toObject(Team::class.java)
            } catch (_: Exception) {
                null
            }
            if (existingTeam != null) {
                val alreadyLeader = uid in existingTeam.leaderUids
                val alreadyMember = uid in existingTeam.memberUids
                if (invite.inviteTypeEnum() == InviteType.SUBMITTER && alreadyMember) {
                    return Result.success(teamId)
                }
                if (invite.inviteTypeEnum() == InviteType.WAR_LEADER && alreadyLeader) {
                    return Result.success(teamId)
                }
            }

            val updates = if (invite.inviteTypeEnum() == InviteType.WAR_LEADER) {
                mapOf(
                    "leaderUids" to FieldValue.arrayUnion(uid),
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            db.collection("teams").document(teamId).update(updates).await()
            Result.success(teamId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(
                IllegalStateException(
                    "Could not join war room. If using Code 1, ensure you signed in as a War Leader or Main Account."
                )
            )
        }
    }

    suspend fun leaveTeam(teamId: String): Result<Unit> {
        val path = "teams/$teamId"
        return try {
            val uid = requireUserId()
            db.collection("teams").document(teamId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(uid),
                    "leaderUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically rotates either Code 1 (T1 / War Leader) or Code 2 (Stat Submitter) for a private team.
     * Only the Team Creator (leaderUid) may rotate codes; the previous invite document is deleted
     * immediately in the same batch so leaked codes stop working right away.
     */
    suspend fun rotateTeamInviteCode(
        team: Team,
        inviteType: InviteType
    ): Result<String> {
        val path = "teams/${team.id}"
        return try {
            val uid = requireUserId()
            if (team.leaderUid != uid) {
                return Result.failure(IllegalStateException("Only the team creator can rotate private team codes."))
            }

            val prefix = if (inviteType == InviteType.WAR_LEADER) "WL" else "SB"
            val oldCode = if (inviteType == InviteType.WAR_LEADER) team.leaderInviteCode else team.submitInviteCode
            val otherCode = if (inviteType == InviteType.WAR_LEADER) team.submitInviteCode else team.leaderInviteCode

            var newCode = ""
            repeat(6) {
                if (newCode.isBlank()) {
                    val candidate = generateInviteCode(prefix, team.allegianceTag)
                    if (candidate != oldCode && candidate != otherCode) {
                        val existing = db.collection("teamInvites").document(candidate).get().await()
                        if (!existing.exists()) {
                            newCode = candidate
                        }
                    }
                }
            }
            if (newCode.isBlank()) {
                return Result.failure(IllegalStateException("Could not generate a unique code right now. Please try again."))
            }

            val teamField = if (inviteType == InviteType.WAR_LEADER) "leaderInviteCode" else "submitInviteCode"
            val newInvitePayload = mapOf(
                "teamId" to team.id,
                "teamName" to team.name,
                "allegianceTag" to team.allegianceTag,
                "inviteType" to inviteType.name,
                "parentMainUsername" to team.parentMainUsername,
                "leaderUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            if (oldCode.isNotBlank()) {
                batch.delete(db.collection("teamInvites").document(oldCode))
            }
            batch.set(db.collection("teamInvites").document(newCode), newInvitePayload)
            batch.update(
                db.collection("teams").document(team.id),
                mapOf(
                    teamField to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- STAT SUBMISSION & HISTORY ---

    suspend fun submitPlayerStats(
        teamId: String,
        draftProfile: PlayerStatProfile,
        existingMemberId: String? = null
    ): Result<String> {
        val cleanName = draftProfile.playerName.trim().take(60)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter a player name."))
        }
        val cleanTag = draftProfile.allegianceTag.trim().removeSurrounding("[", "]").uppercase().take(12)
        val cleanNote = draftProfile.loadoutNote.trim().take(120)
        val normalizedTroop = MainTroop.fromRaw(draftProfile.mainTroop).name

        val bounded = draftProfile.copy(
            teamId = teamId,
            playerName = cleanName,
            allegianceTag = cleanTag,
            keepLevel = draftProfile.keepLevel.coerceIn(1, 60),
            accountPower = draftProfile.accountPower.coerceIn(0L, 100_000_000_000L),
            mainTroop = normalizedTroop,
            troopTier = draftProfile.troopTier.coerceIn(1, 15),
            loadoutNote = cleanNote,
            marchSlots = draftProfile.marchSlots.coerceIn(0, 20),
            marchSize = draftProfile.marchSize.coerceIn(0L, 50_000_000L),
            singleMarchSizeVsPlayer = draftProfile.singleMarchSizeVsPlayer.coerceIn(0L, 50_000_000L),
            marchSizeVsCreatures = draftProfile.marchSizeVsCreatures.coerceIn(0L, 50_000_000L),
            marchSizeVsSop = draftProfile.marchSizeVsSop.coerceIn(0L, 50_000_000L),
            marchSizeReinforcingSop = draftProfile.marchSizeReinforcingSop.coerceIn(0L, 50_000_000L),
            marchSizeReinforcingOwnSop = draftProfile.marchSizeReinforcingOwnSop.coerceIn(0L, 50_000_000L),
            marchSizeVsPlayerOwnedSop = draftProfile.marchSizeVsPlayerOwnedSop.coerceIn(0L, 50_000_000L),
            marchSizeVsStrategicTerrain = draftProfile.marchSizeVsStrategicTerrain.coerceIn(0L, 50_000_000L),
            percentMaxMarchSize = draftProfile.percentMaxMarchSize.coerceIn(0.0, 10_000.0),
            rallyCapacity = draftProfile.rallyCapacity.coerceIn(0L, 100_000_000L),
            reinforcementCapacity = draftProfile.reinforcementCapacity.coerceIn(0L, 100_000_000L),
            troopAttack = draftProfile.troopAttack.coerceIn(0.0, 100_000.0),
            troopDefense = draftProfile.troopDefense.coerceIn(0.0, 100_000.0),
            troopHealth = draftProfile.troopHealth.coerceIn(0.0, 100_000.0),
            troopAttackVsPlayer = draftProfile.troopAttackVsPlayer.coerceIn(0.0, 100_000.0),
            troopDefenseVsPlayer = draftProfile.troopDefenseVsPlayer.coerceIn(0.0, 100_000.0),
            troopHealthVsPlayer = draftProfile.troopHealthVsPlayer.coerceIn(0.0, 100_000.0),
            attackVsInfantry = draftProfile.attackVsInfantry.coerceIn(0.0, 100_000.0),
            attackVsRanged = draftProfile.attackVsRanged.coerceIn(0.0, 100_000.0),
            attackVsCavalry = draftProfile.attackVsCavalry.coerceIn(0.0, 100_000.0),
            attackVsSiege = draftProfile.attackVsSiege.coerceIn(0.0, 100_000.0),
            defenseVsInfantry = draftProfile.defenseVsInfantry.coerceIn(0.0, 100_000.0),
            defenseVsRanged = draftProfile.defenseVsRanged.coerceIn(0.0, 100_000.0),
            defenseVsCavalry = draftProfile.defenseVsCavalry.coerceIn(0.0, 100_000.0),
            defenseVsSiege = draftProfile.defenseVsSiege.coerceIn(0.0, 100_000.0),
            marchingAttackVsPlayer = draftProfile.marchingAttackVsPlayer.coerceIn(0.0, 100_000.0),
            marchingDefenseVsPlayer = draftProfile.marchingDefenseVsPlayer.coerceIn(0.0, 100_000.0),
            marchingHealthVsPlayer = draftProfile.marchingHealthVsPlayer.coerceIn(0.0, 100_000.0),
            defenseVsPlayerAtSop = draftProfile.defenseVsPlayerAtSop.coerceIn(0.0, 100_000.0),
            healthVsPlayerAtSop = draftProfile.healthVsPlayerAtSop.coerceIn(0.0, 100_000.0),
            defenderAttack = draftProfile.defenderAttack.coerceIn(0.0, 100_000.0),
            defenderDefense = draftProfile.defenderDefense.coerceIn(0.0, 100_000.0),
            defenderHealth = draftProfile.defenderHealth.coerceIn(0.0, 100_000.0),
            extendedCombat = draftProfile.extendedCombat
                .filterKeys { it in ExtendedCombatKeys.ALL }
                .mapValues { (_, v) -> v.coerceIn(0.0, 100_000.0) }
                .filterValues { it > 0.0 }
        )
        val enriched = GotBattleEngine.enrichProfile(bounded)

        var path = "teams/$teamId/members"
        return try {
            val uid = requireUserId()
            val membersCol = db.collection("teams").document(teamId).collection("members")
            val isUpdate = !existingMemberId.isNullOrBlank()
            val memberRef = if (isUpdate) {
                membersCol.document(existingMemberId!!)
            } else {
                membersCol.document()
            }
            path = memberRef.path

            val mutablePayload = mutableMapOf<String, Any>(
                "playerName" to enriched.playerName,
                "allegianceTag" to enriched.allegianceTag,
                "keepLevel" to enriched.keepLevel,
                "accountPower" to enriched.accountPower,
                "mainTroop" to enriched.mainTroop,
                "troopTier" to enriched.troopTier,
                "loadoutNote" to enriched.loadoutNote,
                "marchSlots" to enriched.marchSlots,
                "marchSize" to enriched.marchSize,
                "singleMarchSizeVsPlayer" to enriched.singleMarchSizeVsPlayer,
                "marchSizeVsCreatures" to enriched.marchSizeVsCreatures,
                "marchSizeVsSop" to enriched.marchSizeVsSop,
                "marchSizeReinforcingSop" to enriched.marchSizeReinforcingSop,
                "marchSizeReinforcingOwnSop" to enriched.marchSizeReinforcingOwnSop,
                "marchSizeVsPlayerOwnedSop" to enriched.marchSizeVsPlayerOwnedSop,
                "marchSizeVsStrategicTerrain" to enriched.marchSizeVsStrategicTerrain,
                "percentMaxMarchSize" to enriched.percentMaxMarchSize,
                "rallyCapacity" to enriched.rallyCapacity,
                "reinforcementCapacity" to enriched.reinforcementCapacity,
                "troopAttack" to enriched.troopAttack,
                "troopDefense" to enriched.troopDefense,
                "troopHealth" to enriched.troopHealth,
                "troopAttackVsPlayer" to enriched.troopAttackVsPlayer,
                "troopDefenseVsPlayer" to enriched.troopDefenseVsPlayer,
                "troopHealthVsPlayer" to enriched.troopHealthVsPlayer,
                "attackVsInfantry" to enriched.attackVsInfantry,
                "attackVsRanged" to enriched.attackVsRanged,
                "attackVsCavalry" to enriched.attackVsCavalry,
                "attackVsSiege" to enriched.attackVsSiege,
                "defenseVsInfantry" to enriched.defenseVsInfantry,
                "defenseVsRanged" to enriched.defenseVsRanged,
                "defenseVsCavalry" to enriched.defenseVsCavalry,
                "defenseVsSiege" to enriched.defenseVsSiege,
                "marchingAttackVsPlayer" to enriched.marchingAttackVsPlayer,
                "marchingDefenseVsPlayer" to enriched.marchingDefenseVsPlayer,
                "marchingHealthVsPlayer" to enriched.marchingHealthVsPlayer,
                "defenseVsPlayerAtSop" to enriched.defenseVsPlayerAtSop,
                "healthVsPlayerAtSop" to enriched.healthVsPlayerAtSop,
                "defenderAttack" to enriched.defenderAttack,
                "defenderDefense" to enriched.defenderDefense,
                "defenderHealth" to enriched.defenderHealth,
                "extendedCombat" to enriched.extendedCombat,
                "effectivePvpMarchSize" to enriched.effectivePvpMarchSize,
                "effectiveSopMarchSize" to enriched.effectiveSopMarchSize,
                "effectiveMarchPower" to enriched.effectiveMarchPower,
                "stackedMarchingAttack" to enriched.stackedMarchingAttack,
                "stackedMarchingDefense" to enriched.stackedMarchingDefense,
                "stackedMarchingHealth" to enriched.stackedMarchingHealth,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val historyRef = memberRef.collection("history").document()
            val historyOwnerUid = if (isUpdate && draftProfile.ownerUid.isNotBlank()) {
                draftProfile.ownerUid
            } else {
                uid
            }
            val historyPayload = mapOf(
                "teamId" to teamId,
                "memberId" to memberRef.id,
                "ownerUid" to historyOwnerUid,
                "playerName" to enriched.playerName,
                "keepLevel" to enriched.keepLevel,
                "accountPower" to enriched.accountPower,
                "mainTroop" to enriched.mainTroop,
                "troopTier" to enriched.troopTier,
                "effectivePvpMarchSize" to enriched.effectivePvpMarchSize,
                "rallyCapacity" to enriched.rallyCapacity,
                "reinforcementCapacity" to enriched.reinforcementCapacity,
                "effectiveMarchPower" to enriched.effectiveMarchPower,
                "stackedMarchingAttack" to enriched.stackedMarchingAttack,
                "stackedMarchingDefense" to enriched.stackedMarchingDefense,
                "stackedMarchingHealth" to enriched.stackedMarchingHealth,
                "recordedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            if (isUpdate) {
                batch.update(memberRef, mutablePayload)
            } else {
                val createPayload = mutablePayload.toMutableMap().apply {
                    put("teamId", teamId)
                    put("ownerUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                batch.set(memberRef, createPayload)
            }
            batch.set(historyRef, historyPayload)
            batch.commit().await()

            Result.success(memberRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingMemberId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteMember(teamId: String, memberId: String): Result<Unit> {
        val path = "teams/$teamId/members/$memberId"
        return try {
            requireUserId()
            require(teamId.isNotBlank() && memberId.isNotBlank()) { "Invalid team or member ID" }
            db.collection("teams").document(teamId)
                .collection("members").document(memberId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- DISCORD ACTIVITY CHECKS (WAR LEADERS ONLY) ---

    fun observeActivityChecks(teamId: String): Flow<List<ActivityCheck>> = flow {
        val uid = requireUserId()
        require(teamId.isNotBlank()) { "Team ID must not be blank" }
        val path = "teams/$teamId/activityChecks"
        emitAll(
            db.collection("teams")
                .document(teamId)
                .collection("activityChecks")
                .whereEqualTo("teamId", teamId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ActivityCheck::class.java,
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

    fun observeTeamDiscordBotConfig(teamId: String): Flow<TeamDiscordBotConfig?> = flow {
        val uid = requireUserId()
        require(teamId.isNotBlank()) { "Team ID must not be blank" }
        val path = "teams/$teamId/botConfig/default"
        emitAll(
            db.collection("teams")
                .document(teamId)
                .collection("botConfig")
                .document("default")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(TeamDiscordBotConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTeamDiscordBotConfig(
        teamId: String,
        channelId: String,
        defaultTitle: String,
        postMessage: String,
        slots: List<ActivityTimeSlot>
    ): Result<Unit> {
        val cleanChannel = DiscordActivityBotService.cleanSnowflake(channelId)
        val cleanTitle = defaultTitle.trim().take(80)
        val cleanPost = postMessage.trim().take(DiscordActivityBotService.MAX_POST_LENGTH)
        val cleanSlots = slots
            .take(DiscordActivityBotService.MAX_SLOTS)
            .mapIndexed { idx, slot ->
                slot.copy(
                    emoji = slot.emoji.trim().ifBlank { "🟢" }.take(16),
                    label = slot.label.trim().ifBlank { "Slot ${idx + 1}" }.take(60)
                )
            }
        if (cleanSlots.isEmpty()) {
            return Result.failure(IllegalArgumentException("Add at least 1 reaction slot before saving."))
        }
        val path = "teams/$teamId/botConfig/default"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "teamId" to teamId,
                "channelId" to cleanChannel,
                "defaultTitle" to cleanTitle,
                "postMessage" to cleanPost,
                "slotEmojis" to cleanSlots.map { it.emoji },
                "slotLabels" to cleanSlots.map { it.label },
                "updatedByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("teams")
                .document(teamId)
                .collection("botConfig")
                .document("default")
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun savePostedActivityCheck(
        teamId: String,
        title: String,
        notes: String,
        channelId: String,
        messageId: String,
        slots: List<ActivityTimeSlot>,
        createdByName: String
    ): Result<String> {
        val cleanTitle = title.trim().take(80)
        val cleanNotes = notes.trim().take(DiscordActivityBotService.MAX_POST_LENGTH)
        val cleanChannel = DiscordActivityBotService.cleanSnowflake(channelId)
        val cleanMessage = DiscordActivityBotService.cleanSnowflake(messageId)
        val cleanAuthor = createdByName.trim().ifBlank { "War Leader" }.take(60)
        val path = "teams/$teamId/activityChecks"
        return try {
            val uid = requireUserId()
            val ref = db.collection("teams").document(teamId).collection("activityChecks").document()
            val emptyCheckIns = slots.indices.associate { idx -> idx.toString() to emptyList<String>() }
            val payload = mapOf(
                "teamId" to teamId,
                "title" to cleanTitle,
                "notes" to cleanNotes,
                "channelId" to cleanChannel,
                "messageId" to cleanMessage,
                "slotEmojis" to slots.map { it.emoji.trim().take(16) },
                "slotLabels" to slots.map { it.label.trim().take(60) },
                "slotCheckIns" to emptyCheckIns,
                "totalUniqueResponders" to 0,
                "status" to ActivityCheckStatus.OPEN.name,
                "createdByUid" to uid,
                "createdByName" to cleanAuthor,
                "createdAt" to FieldValue.serverTimestamp(),
                "lastSyncedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateActivityCheckSpec(
        teamId: String,
        checkId: String,
        title: String,
        notes: String,
        slots: List<ActivityTimeSlot>,
        remappedCheckIns: Map<String, List<String>>,
        totalUniqueResponders: Int
    ): Result<Unit> {
        val cleanTitle = title.trim().take(80)
        val cleanNotes = notes.trim().take(DiscordActivityBotService.MAX_POST_LENGTH)
        val path = "teams/$teamId/activityChecks/$checkId"
        return try {
            requireUserId()
            db.collection("teams").document(teamId)
                .collection("activityChecks").document(checkId)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "notes" to cleanNotes,
                        "slotEmojis" to slots.map { it.emoji.trim().take(16) },
                        "slotLabels" to slots.map { it.label.trim().take(60) },
                        "slotCheckIns" to remappedCheckIns,
                        "totalUniqueResponders" to totalUniqueResponders.coerceIn(0, 500),
                        "lastSyncedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateActivityCheckReactions(
        teamId: String,
        checkId: String,
        slotCheckIns: Map<String, List<String>>,
        totalUniqueResponders: Int,
        status: ActivityCheckStatus
    ): Result<Unit> {
        val path = "teams/$teamId/activityChecks/$checkId"
        return try {
            requireUserId()
            db.collection("teams").document(teamId)
                .collection("activityChecks").document(checkId)
                .update(
                    mapOf(
                        "slotCheckIns" to slotCheckIns,
                        "totalUniqueResponders" to totalUniqueResponders.coerceIn(0, 500),
                        "status" to status.name,
                        "lastSyncedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteActivityCheck(teamId: String, checkId: String): Result<Unit> {
        val path = "teams/$teamId/activityChecks/$checkId"
        return try {
            requireUserId()
            db.collection("teams").document(teamId)
                .collection("activityChecks").document(checkId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun generateInviteCode(prefix: String, tag: String): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val cleanTag = tag.filter { it in alphabet }.take(2)
        val base = (prefix + cleanTag).take(4)
        val needed = (8 - base.length).coerceAtLeast(3)
        val suffix = buildString {
            repeat(needed) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
        return (base + suffix).take(8)
    }
}
