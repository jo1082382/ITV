package com.example.itv.infrastructure.social

import android.content.Context
import android.util.Log
import com.example.itv.domain.auth.UserProfile
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.CalendarStreakPolicy
import com.example.itv.domain.social.FriendActivityCategory
import com.example.itv.domain.social.FriendActivityPresence
import com.example.itv.domain.social.FriendKnockRecord
import com.example.itv.domain.social.FriendRequestItem
import com.example.itv.domain.social.FriendRequestStatus
import com.example.itv.domain.social.FriendSocialState
import com.example.itv.domain.social.FriendStreakPolicy
import com.example.itv.domain.social.FriendshipRecord
import com.example.itv.domain.social.PublicFriendProfile
import com.example.itv.infrastructure.reward.CalendarRewardStore
import com.example.itv.infrastructure.reward.LevelRewardStore
import com.example.itv.infrastructure.reward.UserRewardStore
import com.example.itv.presentation.coaching.CoachingMonitorService
import com.example.itv.presentation.usage.DailyStampPrefs
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Cloud Firestore 기반 친구 함께하기(Friend Streak) 저장소.
 *
 * - 소셜 로그인 사용자(`!isAnonymous`)에게만 활성화됩니다.
 * - 민감한 수면/사용량 원본은 절대 전송하지 않고, 닉네임·캐릭터·레벨·스트릭·최신 양성 스탬프 날짜만
 *   `public_profiles` / `friendships`에 동기화합니다.
 * - 30초 TTL 캐시로 탭 전환·스크롤 시 불필요한 네트워크 호출을 차단합니다.
 */
internal object FriendStreakRepository {
    private const val TAG = "ITV_FRIEND"
    private const val COL_PUBLIC_PROFILES = "public_profiles"
    private const val COL_FRIEND_CODES = "friend_codes"
    private const val COL_FRIEND_REQUESTS = "friend_requests"
    private const val COL_FRIENDSHIPS = "friendships"
    private const val COL_FRIEND_PRESENCE = "friend_presence"
    private const val COL_FRIEND_KNOCKS = "friend_knocks"

    private const val CACHE_TTL_MS = 60_000L
    private const val NETWORK_TIMEOUT_MS = 10_000L

    private val _state = MutableStateFlow(FriendSocialState())
    val state: StateFlow<FriendSocialState> = _state.asStateFlow()

    @Volatile
    private var lastPresenceUpdatedAtMs: Long = 0L

    @Volatile
    private var appContextRef: Context? = null

    private fun db(): FirebaseFirestore = FirebaseFirestore.getInstance()

    private fun activeSocialUid(): String? {
        val fbUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() ?: return null
        if (fbUser.isAnonymous || fbUser.uid.isBlank()) return null
        return fbUser.uid
    }

    fun reset() {
        lastPresenceUpdatedAtMs = 0L
        FriendActivityPresenceCoordinator.resetInMemory()
        _state.value = FriendSocialState()
        CoachingMonitorService.refreshFriendKnockListener()
    }

    /**
     * 사용자가 내 친구 코드를 복사하거나 공유했을 때 호출합니다.
     * 이후 앱 재실행 시 상대방이 보낸 친구 요청 배지를 놓치지 않도록 앱 시작 자동 동기화를 활성화합니다.
     */
    fun markInviteShared(context: Context, sharedCode: String) {
        val uid = activeSocialUid() ?: return
        if (sharedCode.isBlank() || _state.value.myProfile?.friendCode != sharedCode) return
        val appCtx = context.applicationContext
        appContextRef = appCtx
        FriendActivitySharePrefs.setHasPendingSocialActivity(appCtx, uid, true)
    }

    private fun updateFriendEngagementFlags(uid: String, loaded: FriendSocialState) {
        val ctx = appContextRef ?: return
        val hasFriends = loaded.friends.isNotEmpty()
        val changed = FriendActivitySharePrefs.setHasConfirmedFriends(ctx, uid, hasFriends)
        val hasPending = loaded.incomingRequests.isNotEmpty() || loaded.outgoingRequests.isNotEmpty()
        if (hasPending) {
            FriendActivitySharePrefs.setHasPendingSocialActivity(ctx, uid, true)
        } else if (hasFriends) {
            FriendActivitySharePrefs.setHasPendingSocialActivity(ctx, uid, false)
        }
        if (changed) {
            if (!hasFriends) {
                FriendActivityPresenceCoordinator.resetInMemory()
            }
            CoachingMonitorService.refreshFriendKnockListener()
        }
    }

    /**
     * 내 공개 프로필(친구 코드 포함)을 최신 스트릭 상태로 동기화하고,
     * 양성 스탬프가 새로 찍혔다면 친구들과의 공동 스트릭(Friend Streak)도 원자적으로 갱신합니다.
     */
    suspend fun syncProfileAndLoadDashboard(
        context: Context,
        currentUser: UserProfile?,
        currentStreak: Int,
        bestStreak: Int,
        lastPositiveDate: LocalDate?,
        lastStampTier: DailyHealthTier?,
        forceRefresh: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        val uid = activeSocialUid()
        if (uid == null || currentUser == null || currentUser.isAnonymous) {
            _state.value = FriendSocialState(isSocialSignedIn = false)
            return@withContext
        }

        val reward = runCatching { UserRewardStore.getReward(appCtx) }.getOrNull()
        val charId = runCatching { DailyStampPrefs.getSelectedCharacter(appCtx).id }.getOrDefault("puppy")
        val displayName = resolveDisplayName(currentUser)
        val level = (reward?.currentLevel ?: 1).coerceIn(1, 999)
        val levelPerks = runCatching { LevelRewardStore.getPerks(appCtx, level) }.getOrNull()
        val equippedTitleLevel = levelPerks?.equippedTitleMilestone?.requiredLevel
        val equippedFrameId = levelPerks?.equippedFrame?.id
        val sharingEnabled = FriendActivitySharePrefs.isEnabled(appCtx)
        val knockReceiveEnabled = FriendActivitySharePrefs.isKnockReceiveEnabled(appCtx)

        val now = System.currentTimeMillis()
        val cur = _state.value
        if (!forceRefresh &&
            cur.isSocialSignedIn &&
            cur.myProfile?.uid == uid &&
            cur.isActivitySharingEnabled == sharingEnabled &&
            cur.isFriendKnockReceiveEnabled == knockReceiveEnabled &&
            (now - cur.lastSyncedAtMs) < CACHE_TTL_MS &&
            cur.myProfile.currentStreak == currentStreak &&
            cur.myProfile.lastPositiveDate == lastPositiveDate &&
            cur.myProfile.lastStampTier == lastStampTier &&
            cur.myProfile.characterId == charId &&
            cur.myProfile.displayName == displayName &&
            cur.myProfile.level == level &&
            cur.myProfile.equippedTitleLevel == equippedTitleLevel &&
            cur.myProfile.equippedFrameId == equippedFrameId
        ) {
            return@withContext
        }

        _state.update {
            it.copy(
                isSocialSignedIn = true,
                isActivitySharingEnabled = sharingEnabled,
                isFriendKnockReceiveEnabled = knockReceiveEnabled,
                isLoading = true,
                errorMessage = null
            )
        }

        val result = withTimeoutOrNull(NETWORK_TIMEOUT_MS) {
            runCatching {
                val myProfile = ensureAndUpsertPublicProfile(
                    uid = uid,
                    displayName = displayName,
                    characterId = charId,
                    level = level,
                    currentStreak = currentStreak.coerceIn(0, 3650),
                    bestStreak = bestStreak.coerceIn(0, 3650),
                    lastPositiveDate = lastPositiveDate,
                    lastStampTier = lastStampTier,
                    equippedTitleLevel = equippedTitleLevel,
                    equippedFrameId = equippedFrameId,
                    forceRefresh = forceRefresh
                )

                val today = LocalDate.now()
                fetchDashboardSnapshot(
                    uid = uid,
                    myProfile = myProfile,
                    today = today,
                    isActivitySharingEnabled = sharingEnabled,
                    isFriendKnockReceiveEnabled = knockReceiveEnabled,
                    myPositiveDateToAdvance = lastPositiveDate
                )
            }
        }

        if (result == null) {
            _state.update {
                it.copy(
                    isSocialSignedIn = true,
                    isLoading = false,
                    errorMessage = "네트워크 응답이 지연되고 있어요. 잠시 후 다시 시도해 주세요."
                )
            }
            return@withContext
        }

        result.onSuccess { loaded ->
            updateFriendEngagementFlags(uid, loaded)
            _state.value = loaded.copy(
                isSocialSignedIn = true,
                isLoading = false,
                isBusyAction = false,
                errorMessage = null,
                lastSyncedAtMs = System.currentTimeMillis()
            )
        }.onFailure { err ->
            Log.w(TAG, "syncProfileAndLoadDashboard failed: ${err.message}")
            _state.update {
                it.copy(
                    isSocialSignedIn = true,
                    isLoading = false,
                    errorMessage = friendlyFirestoreError(err)
                )
            }
        }
    }

    /**
     * 로컬 보상/스탬프 저장소(`CalendarRewardStore`, `UserRewardStore`)를 기반으로
     * 내 공개 프로필과 친구 공동 스트릭 대시보드를 동기화합니다.
     */
    suspend fun syncFromLocalStores(
        context: Context,
        currentUser: UserProfile?,
        forceRefresh: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val uid = activeSocialUid()
        if (uid == null || currentUser == null || currentUser.isAnonymous) {
            _state.value = FriendSocialState(isSocialSignedIn = false)
            return@withContext
        }
        val appCtx = context.applicationContext
        val snap = runCatching { CalendarRewardStore.getSnapshot(appCtx) }.getOrNull()
        val reward = runCatching { UserRewardStore.getReward(appCtx) }.getOrNull()
        val summary = if (snap != null) {
            CalendarStreakPolicy.evaluateStreak(
                dayTiers = snap.recentDayTiers,
                today = LocalDate.now(),
                protectedDates = snap.protectedDates,
                availableShields = snap.streakShieldCount,
                availablePoints = reward?.currentPoints ?: 0,
                persistedBestStreak = snap.bestStreak
            )
        } else {
            null
        }
        val latestPos = snap?.recentDayTiers?.entries
            ?.filter { CalendarStreakPolicy.isPositiveStamp(it.value) }
            ?.maxByOrNull { it.key }
        val latestStampTier = snap?.recentDayTiers
            ?.let { FriendStreakPolicy.resolveLatestStampTier(it) }
        syncProfileAndLoadDashboard(
            context = appCtx,
            currentUser = currentUser,
            currentStreak = summary?.currentStreak ?: 0,
            bestStreak = summary?.bestStreak ?: 0,
            lastPositiveDate = latestPos?.key,
            lastStampTier = latestStampTier,
            forceRefresh = forceRefresh
        )
    }

    /**
     * 아침 스탬프(해맑음/웃음/슬픔/화남/아픔)가 방금 확정되었을 때 백그라운드에서 호출되는 경량 동기화 훅.
     * - 모든 확정 스탬프 등급을 `public_profiles.lastStampTier`에 즉시 반영해 친구들도 바뀐 스탬프 얼굴을 볼 수 있습니다.
     * - 양성 스탬프(해맑음/웃음)인 경우 친구 공동 스트릭(Friend Streak)도 함께 전진시킵니다.
     */
    suspend fun notifyMorningStamp(
        context: Context,
        currentUser: UserProfile?,
        date: LocalDate,
        tier: DailyHealthTier
    ) = withContext(Dispatchers.IO) {
        if (!FriendStreakPolicy.isDisplayableStampTier(tier)) return@withContext
        val uid = activeSocialUid() ?: return@withContext
        if (currentUser == null || currentUser.isAnonymous) return@withContext

        runCatching {
            val appCtx = context.applicationContext
            appContextRef = appCtx
            CalendarRewardStore.recordFinalizedStampTier(appCtx, date, tier)
            if (!FriendActivitySharePrefs.hasConfirmedFriends(appCtx, uid)) {
                // 친구가 없는 사용자는 로컬 스탬프만 기록하고 불필요한 서버 동기화를 생략합니다.
                return@withContext
            }
            val snap = CalendarRewardStore.getSnapshot(appCtx)
            val summary = CalendarStreakPolicy.evaluateStreak(
                dayTiers = snap.recentDayTiers,
                today = LocalDate.now(),
                protectedDates = snap.protectedDates,
                availableShields = snap.streakShieldCount,
                availablePoints = UserRewardStore.getReward(appCtx).currentPoints,
                persistedBestStreak = snap.bestStreak
            )
            val latestPositiveDate = if (CalendarStreakPolicy.isPositiveStamp(tier)) {
                date
            } else {
                snap.recentDayTiers.entries
                    .filter { CalendarStreakPolicy.isPositiveStamp(it.value) }
                    .maxByOrNull { it.key }
                    ?.key
            }
            val latestStampTier = FriendStreakPolicy.resolveLatestStampTier(snap.recentDayTiers) ?: tier
            syncProfileAndLoadDashboard(
                context = appCtx,
                currentUser = currentUser,
                currentStreak = summary.currentStreak,
                bestStreak = summary.bestStreak,
                lastPositiveDate = latestPositiveDate,
                lastStampTier = latestStampTier,
                forceRefresh = true
            )
        }.onFailure { err ->
            Log.w(TAG, "notifyMorningStamp failed: ${err.message}")
        }
    }

    suspend fun sendFriendRequestByCode(
        context: Context,
        currentUser: UserProfile?,
        rawCode: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val uid = activeSocialUid()
            ?: return@withContext Result.failure(IllegalStateException("소셜 로그인 후 친구 기능을 이용할 수 있어요."))
        if (currentUser == null || currentUser.isAnonymous) {
            return@withContext Result.failure(IllegalStateException("소셜 로그인 후 친구 기능을 이용할 수 있어요."))
        }

        val code = FriendStreakPolicy.normalizeFriendCode(rawCode)
            ?: return@withContext Result.failure(IllegalArgumentException("친구 코드는 영문·숫자 6자리예요. (예: ABC234)"))

        _state.update { it.copy(isBusyAction = true, errorMessage = null) }
        try {
            val firestore = db()
            val codeDoc = firestore.collection(COL_FRIEND_CODES).document(code).get().awaitTask()
            val targetUid = codeDoc.getString("uid")?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.failure(IllegalStateException("해당 친구 코드를 찾을 수 없어요. 코드를 다시 확인해 주세요."))

            if (targetUid == uid) {
                return@withContext Result.failure(IllegalStateException("내 코드는 친구로 추가할 수 없어요."))
            }

            // 이미 친구인지 확인
            val (pairId, _, _) = FriendStreakPolicy.buildPair(uid, targetUid)
            val existingFriendship = firestore.collection(COL_FRIENDSHIPS).document(pairId).get().awaitTask()
            if (existingFriendship.exists()) {
                return@withContext Result.failure(IllegalStateException("이미 함께 스트릭을 이어가고 있는 친구예요"))
            }

            // 친구 수 상한 확인
            val myFriendsCount = firestore.collection(COL_FRIENDSHIPS)
                .whereArrayContains("members", uid)
                .get()
                .awaitTask()
                .size()
            if (myFriendsCount >= FriendStreakPolicy.MAX_FRIENDS) {
                return@withContext Result.failure(IllegalStateException("친구는 최대 ${FriendStreakPolicy.MAX_FRIENDS}명까지 함께할 수 있어요."))
            }

            // 상대방이 이미 나에게 보낸 PENDING 요청이 있다면 즉시 자동 수락!
            val reverseReqId = FriendStreakPolicy.buildRequestId(targetUid, uid)
            val reverseDoc = firestore.collection(COL_FRIEND_REQUESTS).document(reverseReqId).get().awaitTask()
            val reverseReq = parseFriendRequest(reverseDoc)
            if (reverseReq != null && reverseReq.status == FriendRequestStatus.PENDING) {
                acceptFriendRequestInternal(uid = uid, myDisplayName = resolveDisplayName(currentUser), request = reverseReq)
                refreshDashboardSilent(uid)
                return@withContext Result.success("${reverseReq.fromName}님이 보낸 요청을 수락해 바로 친구가 됐어요")
            }

            // 대상 공개 프로필 조회
            val targetProfile = parsePublicProfile(
                firestore.collection(COL_PUBLIC_PROFILES).document(targetUid).get().awaitTask()
            ) ?: return@withContext Result.failure(IllegalStateException("친구의 프로필을 불러오지 못했어요."))

            // 내 공개 프로필이 아직 없다면 먼저 보장
            val myProfile = _state.value.myProfile ?: ensureMyProfileFromStores(context, uid, currentUser)

            val reqId = FriendStreakPolicy.buildRequestId(uid, targetUid)
            val reqRef = firestore.collection(COL_FRIEND_REQUESTS).document(reqId)
            val existingReq = parseFriendRequest(reqRef.get().awaitTask())
            if (existingReq != null && existingReq.status == FriendRequestStatus.PENDING) {
                return@withContext Result.failure(IllegalStateException("${targetProfile.displayName}님에게 이미 친구 요청을 보냈어요."))
            }

            val now = System.currentTimeMillis()
            if (existingReq != null && (
                    existingReq.status == FriendRequestStatus.DECLINED ||
                        existingReq.status == FriendRequestStatus.ACCEPTED
                    )
            ) {
                reqRef.update(
                    mapOf(
                        "status" to FriendRequestStatus.PENDING.name,
                        "fromName" to myProfile.displayName,
                        "fromCharacterId" to myProfile.characterId,
                        "fromStreak" to myProfile.currentStreak,
                        "updatedAt" to maxOf(now, existingReq.updatedAt)
                    )
                ).awaitTask()
            } else {
                reqRef.set(
                    mapOf(
                        "fromUid" to uid,
                        "toUid" to targetUid,
                        "fromName" to myProfile.displayName,
                        "fromCharacterId" to myProfile.characterId,
                        "fromStreak" to myProfile.currentStreak,
                        "toName" to targetProfile.displayName,
                        "status" to FriendRequestStatus.PENDING.name,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                ).awaitTask()
            }

            refreshDashboardSilent(uid)
            Result.success("${targetProfile.displayName}님에게 친구 요청을 보냈어요")
        } catch (err: Exception) {
            Log.w(TAG, "sendFriendRequestByCode failed: ${err.message}")
            Result.failure(IllegalStateException(friendlyFirestoreError(err)))
        } finally {
            _state.update { it.copy(isBusyAction = false) }
        }
    }

    suspend fun acceptFriendRequest(
        currentUser: UserProfile?,
        request: FriendRequestItem
    ): Result<String> = withContext(Dispatchers.IO) {
        val uid = activeSocialUid()
            ?: return@withContext Result.failure(IllegalStateException("소셜 로그인이 필요해요."))
        if (request.toUid != uid) {
            return@withContext Result.failure(IllegalStateException("권한이 없는 요청이에요."))
        }

        _state.update { it.copy(isBusyAction = true, errorMessage = null) }
        try {
            val myFriendsCount = db().collection(COL_FRIENDSHIPS)
                .whereArrayContains("members", uid)
                .get()
                .awaitTask()
                .size()
            if (myFriendsCount >= FriendStreakPolicy.MAX_FRIENDS) {
                return@withContext Result.failure(IllegalStateException("친구는 최대 ${FriendStreakPolicy.MAX_FRIENDS}명까지 함께할 수 있어요."))
            }

            acceptFriendRequestInternal(uid, resolveDisplayName(currentUser), request)
            refreshDashboardSilent(uid)
            Result.success("${request.fromName}님과 함께 스트릭을 시작했어요")
        } catch (err: Exception) {
            Log.w(TAG, "acceptFriendRequest failed: ${err.message}")
            Result.failure(IllegalStateException(friendlyFirestoreError(err)))
        } finally {
            _state.update { it.copy(isBusyAction = false) }
        }
    }

    suspend fun declineFriendRequest(request: FriendRequestItem): Result<String> = withContext(Dispatchers.IO) {
        val uid = activeSocialUid()
            ?: return@withContext Result.failure(IllegalStateException("소셜 로그인이 필요해요."))
        if (request.toUid != uid) {
            return@withContext Result.failure(IllegalStateException("권한이 없는 요청이에요."))
        }
        _state.update { it.copy(isBusyAction = true, errorMessage = null) }
        try {
            val now = System.currentTimeMillis()
            db().collection(COL_FRIEND_REQUESTS).document(request.id).update(
                mapOf(
                    "status" to FriendRequestStatus.DECLINED.name,
                    "updatedAt" to maxOf(now, request.updatedAt)
                )
            ).awaitTask()
            refreshDashboardSilent(uid)
            Result.success("친구 요청을 거절했어요.")
        } catch (err: Exception) {
            Log.w(TAG, "declineFriendRequest failed: ${err.message}")
            Result.failure(IllegalStateException(friendlyFirestoreError(err)))
        } finally {
            _state.update { it.copy(isBusyAction = false) }
        }
    }

    suspend fun cancelSentRequest(request: FriendRequestItem): Result<String> = withContext(Dispatchers.IO) {
        val uid = activeSocialUid()
            ?: return@withContext Result.failure(IllegalStateException("소셜 로그인이 필요해요."))
        if (request.fromUid != uid) {
            return@withContext Result.failure(IllegalStateException("권한이 없는 요청이에요."))
        }
        _state.update { it.copy(isBusyAction = true, errorMessage = null) }
        try {
            db().collection(COL_FRIEND_REQUESTS).document(request.id).delete().awaitTask()
            refreshDashboardSilent(uid)
            Result.success("보낸 요청을 취소했어요.")
        } catch (err: Exception) {
            Log.w(TAG, "cancelSentRequest failed: ${err.message}")
            Result.failure(IllegalStateException(friendlyFirestoreError(err)))
        } finally {
            _state.update { it.copy(isBusyAction = false) }
        }
    }

    suspend fun removeFriend(pairId: String): Result<String> = withContext(Dispatchers.IO) {
        val uid = activeSocialUid()
            ?: return@withContext Result.failure(IllegalStateException("소셜 로그인이 필요해요."))
        _state.update { it.copy(isBusyAction = true, errorMessage = null) }
        try {
            val removedFriendUid = _state.value.friends
                .firstOrNull { it.friendship.pairId == pairId }
                ?.friendUid
            db().collection(COL_FRIENDSHIPS).document(pairId).delete().awaitTask()
            if (removedFriendUid != null) {
                appContextRef?.let { ctx ->
                    FriendActivitySharePrefs.removeFavoriteFriend(ctx, uid, removedFriendUid)
                }
            }
            refreshDashboardSilent(uid)
            Result.success("친구 목록에서 해제했어요.")
        } catch (err: Exception) {
            Log.w(TAG, "removeFriend failed: ${err.message}")
            Result.failure(IllegalStateException(friendlyFirestoreError(err)))
        } finally {
            _state.update { it.copy(isBusyAction = false) }
        }
    }

    suspend fun sendNudge(pairId: String, message: String): Result<String> = withContext(Dispatchers.IO) {
        val uid = activeSocialUid()
            ?: return@withContext Result.failure(IllegalStateException("소셜 로그인이 필요해요."))
        _state.update { it.copy(isBusyAction = true, errorMessage = null) }
        try {
            val firestore = db()
            val ref = firestore.collection(COL_FRIENDSHIPS).document(pairId)
            val today = LocalDate.now()
            val now = System.currentTimeMillis()
            var alreadySent = false

            firestore.runTransaction { tx ->
                val snap = tx.get(ref)
                val record = parseFriendship(snap) ?: error("친구 정보를 찾을 수 없어요.")
                val updated = FriendStreakPolicy.applyMemberNudge(
                    friendship = record,
                    actorUid = uid,
                    message = message,
                    today = today,
                    nowMs = now
                )
                if (updated == null) {
                    alreadySent = true
                    return@runTransaction null
                }
                val isA = uid == record.uidA
                val fields = if (isA) {
                    mapOf(
                        "aLastNudgeDate" to updated.aLastNudgeDate?.toString(),
                        "aLastNudgeMsg" to updated.aLastNudgeMsg,
                        "aLastNudgeAt" to updated.aLastNudgeAt,
                        "updatedAt" to updated.updatedAt
                    )
                } else {
                    mapOf(
                        "bLastNudgeDate" to updated.bLastNudgeDate?.toString(),
                        "bLastNudgeMsg" to updated.bLastNudgeMsg,
                        "bLastNudgeAt" to updated.bLastNudgeAt,
                        "updatedAt" to updated.updatedAt
                    )
                }
                tx.update(ref, fields)
                null
            }.awaitTask()

            if (alreadySent) {
                return@withContext Result.failure(IllegalStateException("오늘은 이미 응원을 보냈어요. 내일 다시 응원해 보세요"))
            }

            refreshDashboardSilent(uid)
            Result.success("친구에게 따뜻한 응원을 보냈어요")
        } catch (err: Exception) {
            Log.w(TAG, "sendNudge failed: ${err.message}")
            Result.failure(IllegalStateException(friendlyFirestoreError(err)))
        } finally {
            _state.update { it.copy(isBusyAction = false) }
        }
    }

    /**
     * 친구 탭 '설정'에서 실시간 사용 카테고리 공유를 켜거나 끕니다 (기본값 OFF).
     * - 끄면 즉시 Firestore `friend_presence/{uid}` 문서를 삭제해 친구 화면에서 사라집니다.
     * - 켜면 즉시 현재 상태(`RESTING`)를 게시해 내 프로필 미리보기와 친구 목록에 반영됩니다.
     */
    suspend fun setActivitySharingEnabled(
        context: Context,
        enabled: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        val uid = activeSocialUid()
            ?: return@withContext Result.failure(IllegalStateException("소셜 로그인 후 설정을 변경할 수 있어요."))
        val hasFriends = _state.value.friends.isNotEmpty() ||
            FriendActivitySharePrefs.hasConfirmedFriends(appCtx, uid)

        _state.update { it.copy(isBusyAction = true, errorMessage = null) }
        try {
            FriendActivitySharePrefs.setEnabled(appCtx, enabled)
            if (!enabled) {
                val hadPublishedPresence = _state.value.myActivityPresence != null ||
                    lastPresenceUpdatedAtMs > 0L ||
                    hasFriends
                FriendActivityPresenceCoordinator.resetInMemory()
                if (hadPublishedPresence) {
                    clearMyActivityPresence()
                }
                _state.update {
                    it.copy(
                        isActivitySharingEnabled = false,
                        myActivityPresence = null
                    )
                }
                Result.success("사용 카테고리 공유를 껐어요. 내 활동 상태를 바로 지웠어요")
            } else if (!hasFriends) {
                _state.update {
                    it.copy(
                        isActivitySharingEnabled = true,
                        myActivityPresence = null
                    )
                }
                Result.success("사용 카테고리 공유를 켰어요. 친구가 생기면 현재 활동이 자동으로 공유돼요")
            } else {
                val nowMs = System.currentTimeMillis()
                val expiresAtMs = nowMs + FriendStreakPolicy.ACTIVITY_PRESENCE_TTL_MS
                _state.update { it.copy(isActivitySharingEnabled = true) }
                val published = publishMyActivityPresence(
                    category = FriendActivityCategory.RESTING,
                    startedAtMs = nowMs,
                    expiresAtMs = expiresAtMs,
                    nowWallMs = nowMs
                )
                FriendActivityPresenceCoordinator.seedPublishedPresence(published)
                Result.success("사용 카테고리 공유를 켰어요. 친구에게 현재 활동이 표시돼요")
            }
        } catch (err: Exception) {
            Log.w(TAG, "setActivitySharingEnabled($enabled) failed: ${err.message}")
            Result.failure(IllegalStateException(friendlyFirestoreError(err)))
        } finally {
            _state.update { it.copy(isBusyAction = false) }
        }
    }

    /**
     * `friend_presence/{uid}` 문서에 현재 활동 카테고리(앱 이름·민감 정보 없음)를 게시합니다.
     * Firestore 보안 규칙에 따라 본인 및 상호 수락된 친구만 단건 조회(`get`)할 수 있습니다.
     */
    suspend fun publishMyActivityPresence(
        category: FriendActivityCategory,
        startedAtMs: Long,
        expiresAtMs: Long,
        nowWallMs: Long = System.currentTimeMillis()
    ): FriendActivityPresence? = withContext(Dispatchers.IO) {
        val uid = activeSocialUid() ?: return@withContext null
        val updatedAt = maxOf(nowWallMs, lastPresenceUpdatedAtMs)
        val safeStartedAt = startedAtMs.coerceIn(1_577_836_800_000L, updatedAt + 60_000L)
        val safeExpiresAt = expiresAtMs.coerceIn(safeStartedAt, updatedAt + 3_600_000L)

        val payload = mapOf(
            "uid" to uid,
            "category" to category.name,
            "startedAtMs" to safeStartedAt,
            "expiresAtMs" to safeExpiresAt,
            "updatedAt" to updatedAt
        )
        runCatching {
            withTimeoutOrNull(NETWORK_TIMEOUT_MS) {
                db().collection(COL_FRIEND_PRESENCE)
                    .document(uid)
                    .set(payload)
                    .awaitTask()
            } ?: error("Presence write timed out")
            lastPresenceUpdatedAtMs = updatedAt
            val presence = FriendActivityPresence(
                uid = uid,
                category = category,
                startedAtMs = safeStartedAt,
                expiresAtMs = safeExpiresAt,
                updatedAt = updatedAt
            )
            _state.update { cur ->
                if (cur.isActivitySharingEnabled) cur.copy(myActivityPresence = presence) else cur
            }
            presence
        }.onFailure { err ->
            Log.w(TAG, "publishMyActivityPresence failed: ${err.message}")
        }.getOrNull()
    }

    /**
     * `friend_presence/{uid}` 문서를 즉시 삭제합니다 (공유 끄기·민감 앱 전환·로그아웃 시 호출).
     */
    suspend fun clearMyActivityPresence() = withContext(Dispatchers.IO) {
        val uid = activeSocialUid() ?: return@withContext
        runCatching {
            withTimeoutOrNull(NETWORK_TIMEOUT_MS) {
                db().collection(COL_FRIEND_PRESENCE)
                    .document(uid)
                    .delete()
                    .awaitTask()
            }
            _state.update { it.copy(myActivityPresence = null) }
        }.onFailure { err ->
            Log.w(TAG, "clearMyActivityPresence failed: ${err.message}")
        }
    }

    /**
     * 친구 프로필에서 즐겨찾기를 켜거나 끕니다 (로컬 영속 저장 · 즉시 최상단 즐겨찾기 목록에 반영).
     */
    suspend fun toggleFriendFavorite(
        context: Context,
        friendUid: String,
        friendName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        val uid = activeSocialUid()
            ?: return@withContext Result.failure(IllegalStateException("소셜 로그인 후 즐겨찾기를 변경할 수 있어요."))
        if (friendUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("친구 정보를 확인할 수 없어요."))
        }
        val currentFavorites = FriendActivitySharePrefs.getFavoriteFriendUids(appCtx, uid)
        val nextFavorite = friendUid !in currentFavorites
        val updatedFavorites = FriendActivitySharePrefs.setFavoriteFriend(appCtx, uid, friendUid, nextFavorite)
        _state.update { cur ->
            val updatedList = cur.friends.map { item ->
                item.copy(isFavorite = item.friendUid in updatedFavorites)
            }
            cur.copy(friends = FriendStreakPolicy.sortFriendViewItems(updatedList))
        }
        if (nextFavorite) {
            Result.success("${friendName}님을 즐겨찾기에 담아뒀어요")
        } else {
            Result.success("${friendName}님을 즐겨찾기에서 뺐어요")
        }
    }

    /**
     * 친구 탭 '설정'에서 친구 '똑똑' 알림 받기를 켜거나 끕니다 (기본값 ON).
     */
    suspend fun setFriendKnockReceiveEnabled(
        context: Context,
        enabled: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        appContextRef = context.applicationContext
        FriendActivitySharePrefs.setKnockReceiveEnabled(context.applicationContext, enabled)
        _state.update { it.copy(isFriendKnockReceiveEnabled = enabled) }
        CoachingMonitorService.refreshFriendKnockListener()
        if (enabled) {
            Result.success("친구 '똑똑' 알림 받기를 켰어요. 친구가 똑똑하면 부드럽게 알려드릴게요")
        } else {
            Result.success("친구 '똑똑' 알림 받기를 껐어요. 친구가 보낸 똑똑이 화면에 뜨지 않아요")
        }
    }

    /**
     * 현재 폰을 사용 중인 친구에게 '똑똑' 사전 개입을 보냅니다.
     * - 1쌍 방향당 1문서(`friend_knocks/{fromUid}__{toUid}`)만 사용하여 용량/쓰기 비용을 최소화합니다.
     * - 동일 친구에게는 30분 쿨다운이 클라이언트와 Firestore 보안 규칙 양쪽에서 보장됩니다.
     */
    suspend fun sendFriendKnock(
        currentUser: UserProfile?,
        friendUid: String,
        friendName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val uid = activeSocialUid()
            ?: return@withContext Result.failure(IllegalStateException("소셜 로그인 후 똑똑을 보낼 수 있어요."))
        if (friendUid.isBlank() || friendUid == uid) {
            return@withContext Result.failure(IllegalArgumentException("대상을 확인할 수 없어요."))
        }

        _state.update { it.copy(isBusyAction = true, errorMessage = null) }
        try {
            val firestore = db()
            val nowMs = System.currentTimeMillis()
            val latestPresence = runCatching {
                parseActivityPresence(
                    firestore.collection(COL_FRIEND_PRESENCE).document(friendUid).get().awaitTask()
                )
            }.getOrNull()
            if (!FriendStreakPolicy.isFriendActivelyUsingPhone(latestPresence, nowMs)) {
                return@withContext Result.failure(
                    IllegalStateException("${friendName}님이 지금 쉬고 있거나 활동 공유가 꺼져 있어 똑똑을 보낼 수 없어요.")
                )
            }

            val senderName = _state.value.myProfile?.displayName?.takeIf { it.isNotBlank() }
                ?: resolveDisplayName(currentUser)
            val knockId = FriendStreakPolicy.buildKnockId(uid, friendUid)
            val knockRef = firestore.collection(COL_FRIEND_KNOCKS).document(knockId)
            val message = FriendStreakPolicy.buildFriendlyKnockMessage(senderName, nowMs)
            val expiresAtMs = nowMs + FriendStreakPolicy.FRIEND_KNOCK_TTL_MS

            var cooldownRemainMs = 0L
            firestore.runTransaction { tx ->
                val existing = tx.get(knockRef)
                if (existing.exists()) {
                    val prevCreatedAt = existing.getLong("createdAt") ?: 0L
                    val remain = FriendStreakPolicy.knockCooldownRemainingMs(prevCreatedAt, nowMs)
                    if (remain > 0L) {
                        cooldownRemainMs = remain
                        return@runTransaction null
                    }
                }
                tx.set(
                    knockRef,
                    mapOf(
                        "fromUid" to uid,
                        "toUid" to friendUid,
                        "fromName" to senderName.take(30).ifBlank { "친구" },
                        "message" to message.take(100),
                        "createdAt" to nowMs,
                        "expiresAtMs" to expiresAtMs,
                        "consumed" to false,
                        "consumedAt" to null
                    )
                )
                null
            }.awaitTask()

            if (cooldownRemainMs > 0L) {
                val remainMin = ((cooldownRemainMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                return@withContext Result.failure(
                    IllegalStateException("이미 똑똑을 보냈어요. 약 ${remainMin}분 뒤에 다시 똑똑할 수 있어요.")
                )
            }

            _state.update { cur ->
                cur.copy(
                    friends = cur.friends.map { item ->
                        if (item.friendUid == friendUid) {
                            item.copy(
                                lastSentKnockAtMs = nowMs,
                                activityPresence = FriendStreakPolicy.resolveActivePresence(latestPresence, nowMs)
                                    ?: item.activityPresence
                            )
                        } else {
                            item
                        }
                    }
                )
            }
            Result.success("${friendName}님에게 똑똑 노크를 보냈어요")
        } catch (err: Exception) {
            Log.w(TAG, "sendFriendKnock failed: ${err.message}")
            Result.failure(IllegalStateException(friendlyFirestoreError(err)))
        } finally {
            _state.update { it.copy(isBusyAction = false) }
        }
    }

    /**
     * 나에게 도착한 미소비 '똑똑' 문서를 실시간으로 구독합니다 (폴링 없음 · 이벤트 푸시 전용).
     */
    fun observeIncomingFriendKnocks(
        onIncomingKnock: (FriendKnockRecord) -> Unit
    ): ListenerRegistration? {
        val uid = activeSocialUid() ?: return null
        return runCatching {
            db().collection(COL_FRIEND_KNOCKS)
                .whereEqualTo("toUid", uid)
                .whereEqualTo("consumed", false)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "observeIncomingFriendKnocks error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null || snapshot.isEmpty) return@addSnapshotListener
                    val nowMs = System.currentTimeMillis()
                    snapshot.documents
                        .mapNotNull(::parseFriendKnock)
                        .sortedByDescending { it.createdAt }
                        .forEach { knock ->
                            if (FriendStreakPolicy.isIncomingKnockValid(knock, nowMs)) {
                                onIncomingKnock(knock)
                            } else if (!knock.consumed && nowMs > knock.expiresAtMs) {
                                // 만료된 노크는 조용히 소비 처리하여 다음 스냅샷에 다시 내려오지 않게 정리
                                markFriendKnockConsumedAsync(knock.id, knock.createdAt)
                            }
                        }
                }
        }.onFailure { err ->
            Log.w(TAG, "observeIncomingFriendKnocks register failed: ${err.message}")
        }.getOrNull()
    }

    /**
     * 수신한 '똑똑' 문서를 소비 완료(`consumed = true`) 처리합니다.
     */
    fun markFriendKnockConsumedAsync(knockId: String, createdAt: Long) {
        if (knockId.isBlank() || activeSocialUid() == null) return
        val consumedAt = maxOf(System.currentTimeMillis(), createdAt)
        runCatching {
            db().collection(COL_FRIEND_KNOCKS)
                .document(knockId)
                .update(
                    mapOf(
                        "consumed" to true,
                        "consumedAt" to consumedAt
                    )
                )
        }.onFailure { err ->
            Log.w(TAG, "markFriendKnockConsumedAsync($knockId) failed: ${err.message}")
        }
    }

    // -------------------------------------------------------------------------
    // Internal Firestore Helpers
    // -------------------------------------------------------------------------

    private suspend fun acceptFriendRequestInternal(
        uid: String,
        myDisplayName: String,
        request: FriendRequestItem
    ) {
        val firestore = db()
        val reqRef = firestore.collection(COL_FRIEND_REQUESTS).document(request.id)
        val (pairId, uidA, uidB) = FriendStreakPolicy.buildPair(request.fromUid, uid)
        val pairRef = firestore.collection(COL_FRIENDSHIPS).document(pairId)
        val now = System.currentTimeMillis()

        firestore.runTransaction { tx ->
            val reqSnap = tx.get(reqRef)
            val status = reqSnap.getString("status")
            if (!reqSnap.exists() || status != FriendRequestStatus.PENDING.name) {
                error("이미 처리되었거나 만료된 친구 요청이에요.")
            }
            val existingPair = tx.get(pairRef)
            val prevUpdatedAt = reqSnap.getLong("updatedAt") ?: now
            tx.update(
                reqRef,
                mapOf(
                    "status" to FriendRequestStatus.ACCEPTED.name,
                    "toName" to myDisplayName,
                    "updatedAt" to maxOf(now, prevUpdatedAt)
                )
            )
            if (!existingPair.exists()) {
                tx.set(
                    pairRef,
                    mapOf(
                        "uidA" to uidA,
                        "uidB" to uidB,
                        "members" to listOf(uidA, uidB),
                        "friendStreak" to 0,
                        "bestFriendStreak" to 0,
                        "lastJointDate" to null,
                        "aLastPositiveDate" to null,
                        "bLastPositiveDate" to null,
                        "aLastNudgeDate" to null,
                        "bLastNudgeDate" to null,
                        "aLastNudgeMsg" to null,
                        "bLastNudgeMsg" to null,
                        "aLastNudgeAt" to null,
                        "bLastNudgeAt" to null,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
            }
            null
        }.awaitTask()
    }

    private suspend fun ensureMyProfileFromStores(
        context: Context,
        uid: String,
        currentUser: UserProfile
    ): PublicFriendProfile {
        val appCtx = context.applicationContext
        val snap = CalendarRewardStore.getSnapshot(appCtx)
        val reward = UserRewardStore.getReward(appCtx)
        val charId = DailyStampPrefs.getSelectedCharacter(appCtx).id
        val summary = CalendarStreakPolicy.evaluateStreak(
            dayTiers = snap.recentDayTiers,
            today = LocalDate.now(),
            protectedDates = snap.protectedDates,
            availableShields = snap.streakShieldCount,
            availablePoints = reward.currentPoints,
            persistedBestStreak = snap.bestStreak
        )
        val latestPos = snap.recentDayTiers.entries
            .filter { CalendarStreakPolicy.isPositiveStamp(it.value) }
            .maxByOrNull { it.key }
        val latestStampTier = FriendStreakPolicy.resolveLatestStampTier(snap.recentDayTiers)
        val safeLevel = reward.currentLevel.coerceIn(1, 999)
        val levelPerks = runCatching { LevelRewardStore.getPerks(appCtx, safeLevel) }.getOrNull()
        return ensureAndUpsertPublicProfile(
            uid = uid,
            displayName = resolveDisplayName(currentUser),
            characterId = charId,
            level = safeLevel,
            currentStreak = summary.currentStreak.coerceIn(0, 3650),
            bestStreak = summary.bestStreak.coerceIn(0, 3650),
            lastPositiveDate = latestPos?.key,
            lastStampTier = latestStampTier,
            equippedTitleLevel = levelPerks?.equippedTitleMilestone?.requiredLevel,
            equippedFrameId = levelPerks?.equippedFrame?.id
        )
    }

    private suspend fun ensureAndUpsertPublicProfile(
        uid: String,
        displayName: String,
        characterId: String,
        level: Int,
        currentStreak: Int,
        bestStreak: Int,
        lastPositiveDate: LocalDate?,
        lastStampTier: DailyHealthTier?,
        equippedTitleLevel: Int? = null,
        equippedFrameId: String? = null,
        forceRefresh: Boolean = false
    ): PublicFriendProfile {
        val safeDisplayName = displayName.take(30).ifBlank { "ITV 사용자" }
        val safeCharId = characterId.take(30).ifBlank { "puppy" }
        val safeLevel = level.coerceIn(1, 999)
        val safeStreak = currentStreak.coerceIn(0, 3650)
        val safeBestStreak = bestStreak.coerceIn(0, 3650)
        val safeTier = lastStampTier?.takeIf {
            it.name in setOf("GOLD", "SILVER", "BRONZE", "WARNING", "CRITICAL")
        }
        val safeTitleLevel = equippedTitleLevel?.takeIf { it in 1..safeLevel }
        val safeFrameId = equippedFrameId?.take(30)?.takeIf { it.isNotBlank() }

        val cached = _state.value.myProfile
        if (!forceRefresh &&
            cached != null &&
            cached.uid == uid &&
            FriendStreakPolicy.isValidFriendCode(cached.friendCode) &&
            FriendStreakPolicy.isPublicProfileUnchanged(
                existing = cached,
                displayName = safeDisplayName,
                characterId = safeCharId,
                level = safeLevel,
                currentStreak = safeStreak,
                bestStreak = safeBestStreak,
                lastPositiveDate = lastPositiveDate,
                lastStampTier = safeTier,
                equippedTitleLevel = safeTitleLevel,
                equippedFrameId = safeFrameId
            )
        ) {
            return cached
        }

        val firestore = db()
        val profileRef = firestore.collection(COL_PUBLIC_PROFILES).document(uid)
        val existing = parsePublicProfile(profileRef.get().awaitTask())
        val now = System.currentTimeMillis()

        if (existing != null &&
            FriendStreakPolicy.isValidFriendCode(existing.friendCode) &&
            FriendStreakPolicy.isPublicProfileUnchanged(
                existing = existing,
                displayName = safeDisplayName,
                characterId = safeCharId,
                level = safeLevel,
                currentStreak = safeStreak,
                bestStreak = safeBestStreak,
                lastPositiveDate = lastPositiveDate,
                lastStampTier = safeTier,
                equippedTitleLevel = safeTitleLevel,
                equippedFrameId = safeFrameId
            )
        ) {
            return existing
        }

        val friendCode = existing?.friendCode?.takeIf { FriendStreakPolicy.isValidFriendCode(it) }
            ?: allocateUniqueFriendCode(firestore, uid, now)
        val updatedAtMs = maxOf(now, existing?.updatedAt ?: 0L)

        val basePayload = mapOf(
            "uid" to uid,
            "friendCode" to friendCode,
            "displayName" to safeDisplayName,
            "characterId" to safeCharId,
            "level" to safeLevel,
            "currentStreak" to safeStreak,
            "bestStreak" to safeBestStreak,
            "lastPositiveDate" to lastPositiveDate?.toString(),
            "lastStampTier" to safeTier?.name,
            "updatedAt" to updatedAtMs
        )
        val extendedPayload = basePayload + mapOf(
            "equippedTitleLevel" to safeTitleLevel,
            "equippedFrameId" to safeFrameId
        )
        runCatching {
            profileRef.set(extendedPayload).awaitTask()
        }.onFailure { err ->
            val msg = err.message.orEmpty()
            if (msg.contains("PERMISSION_DENIED", ignoreCase = true)) {
                // 아직 확장 규칙(equippedTitleLevel/equippedFrameId)이 배포되지 않은 환경에서도
                // 친구 동기화가 실패하지 않도록 기존 10필드 스키마로 안전하게 폴백합니다.
                profileRef.set(basePayload).awaitTask()
            } else {
                throw err
            }
        }

        return PublicFriendProfile(
            uid = uid,
            friendCode = friendCode,
            displayName = safeDisplayName,
            characterId = safeCharId,
            level = safeLevel,
            currentStreak = safeStreak,
            bestStreak = safeBestStreak,
            lastPositiveDate = lastPositiveDate,
            lastStampTier = safeTier,
            updatedAt = updatedAtMs,
            equippedTitleLevel = safeTitleLevel,
            equippedFrameId = safeFrameId
        )
    }

    private suspend fun allocateUniqueFriendCode(
        firestore: FirebaseFirestore,
        uid: String,
        now: Long
    ): String {
        repeat(6) {
            val candidate = FriendStreakPolicy.generateFriendCode()
            val codeRef = firestore.collection(COL_FRIEND_CODES).document(candidate)
            val created = runCatching {
                firestore.runTransaction { tx ->
                    val snap = tx.get(codeRef)
                    if (snap.exists()) {
                        if (snap.getString("uid") == uid) return@runTransaction true
                        return@runTransaction false
                    }
                    tx.set(codeRef, mapOf("uid" to uid, "createdAt" to now))
                    true
                }.awaitTask()
            }.getOrDefault(false)
            if (created) return candidate
        }
        error("고유 친구 코드 생성에 실패했습니다. 다시 시도해 주세요.")
    }

    private suspend fun advanceFriendshipIfNeeded(
        firestore: FirebaseFirestore,
        uid: String,
        doc: DocumentSnapshot,
        current: FriendshipRecord,
        positiveDate: LocalDate,
        nowMs: Long
    ): FriendshipRecord {
        val previewNext = FriendStreakPolicy.applyMemberPositiveDate(
            friendship = current,
            actorUid = uid,
            positiveDate = positiveDate,
            nowMs = nowMs
        )
        if (previewNext == current) return current

        return runCatching {
            firestore.runTransaction { tx ->
                val fresh = parseFriendship(tx.get(doc.reference)) ?: return@runTransaction current
                val next = FriendStreakPolicy.applyMemberPositiveDate(
                    friendship = fresh,
                    actorUid = uid,
                    positiveDate = positiveDate,
                    nowMs = System.currentTimeMillis()
                )
                if (next == fresh) return@runTransaction fresh
                val isA = uid == fresh.uidA
                val updates = mutableMapOf<String, Any?>(
                    "friendStreak" to next.friendStreak,
                    "bestFriendStreak" to next.bestFriendStreak,
                    "lastJointDate" to next.lastJointDate?.toString(),
                    "updatedAt" to next.updatedAt
                )
                if (isA) {
                    updates["aLastPositiveDate"] = next.aLastPositiveDate?.toString()
                } else {
                    updates["bLastPositiveDate"] = next.bLastPositiveDate?.toString()
                }
                tx.update(doc.reference, updates)
                next
            }.awaitTask()
        }.onFailure { err ->
            Log.w(TAG, "advanceFriendshipIfNeeded(${doc.id}) failed: ${err.message}")
        }.getOrDefault(current)
    }

    private suspend fun refreshDashboardSilent(uid: String) {
        val myProfile = _state.value.myProfile
            ?: parsePublicProfile(db().collection(COL_PUBLIC_PROFILES).document(uid).get().awaitTask())
            ?: return
        val sharingEnabled = _state.value.isActivitySharingEnabled
        val knockReceiveEnabled = _state.value.isFriendKnockReceiveEnabled
        val loaded = fetchDashboardSnapshot(
            uid = uid,
            myProfile = myProfile,
            today = LocalDate.now(),
            isActivitySharingEnabled = sharingEnabled,
            isFriendKnockReceiveEnabled = knockReceiveEnabled
        )
        updateFriendEngagementFlags(uid, loaded)
        _state.value = loaded.copy(
            isSocialSignedIn = true,
            isLoading = false,
            isBusyAction = false,
            errorMessage = null,
            lastSyncedAtMs = System.currentTimeMillis()
        )
    }

    private suspend fun fetchDashboardSnapshot(
        uid: String,
        myProfile: PublicFriendProfile,
        today: LocalDate,
        isActivitySharingEnabled: Boolean,
        isFriendKnockReceiveEnabled: Boolean,
        myPositiveDateToAdvance: LocalDate? = null
    ): FriendSocialState = coroutineScope {
        val firestore = db()
        val nowMs = System.currentTimeMillis()
        val friendshipsDeferred = async {
            firestore.collection(COL_FRIENDSHIPS)
                .whereArrayContains("members", uid)
                .get()
                .awaitTask()
        }
        val incomingDeferred = async {
            firestore.collection(COL_FRIEND_REQUESTS)
                .whereEqualTo("toUid", uid)
                .whereEqualTo("status", FriendRequestStatus.PENDING.name)
                .get()
                .awaitTask()
        }
        val outgoingDeferred = async {
            firestore.collection(COL_FRIEND_REQUESTS)
                .whereEqualTo("fromUid", uid)
                .whereEqualTo("status", FriendRequestStatus.PENDING.name)
                .get()
                .awaitTask()
        }

        val friendshipPairs = friendshipsDeferred.await().documents.mapNotNull { doc ->
            parseFriendship(doc)?.let { doc to it }
        }
        val incoming = incomingDeferred.await().documents
            .mapNotNull(::parseFriendRequest)
            .sortedByDescending { it.createdAt }
        val outgoing = outgoingDeferred.await().documents
            .mapNotNull(::parseFriendRequest)
            .sortedByDescending { it.createdAt }

        val friendUids = friendshipPairs.map { (_, f) -> if (f.uidA == uid) f.uidB else f.uidA }.distinct()
        val profileUidsToFetch = buildSet {
            addAll(friendUids)
            incoming.forEach { req -> add(req.fromUid) }
        }

        val myPresenceDeferred: kotlinx.coroutines.Deferred<FriendActivityPresence?>? =
            if (isActivitySharingEnabled && friendUids.isNotEmpty()) {
                async {
                    runCatching {
                        parseActivityPresence(
                            firestore.collection(COL_FRIEND_PRESENCE).document(uid).get().awaitTask()
                        )
                    }.getOrNull()
                }
            } else {
                null
            }

        val advancedFriendshipsDeferred = friendshipPairs.map { (doc, record) ->
            async {
                if (myPositiveDateToAdvance != null) {
                    advanceFriendshipIfNeeded(
                        firestore = firestore,
                        uid = uid,
                        doc = doc,
                        current = record,
                        positiveDate = myPositiveDateToAdvance,
                        nowMs = nowMs
                    )
                } else {
                    record
                }
            }
        }
        val sentKnocksDeferred: kotlinx.coroutines.Deferred<Map<String, Long>>? = if (friendUids.isNotEmpty()) {
            async {
                runCatching {
                    firestore.collection(COL_FRIEND_KNOCKS)
                        .whereEqualTo("fromUid", uid)
                        .get()
                        .awaitTask()
                        .documents
                        .mapNotNull(::parseFriendKnock)
                        .associate { it.toUid to it.createdAt }
                }.getOrDefault(emptyMap())
            }
        } else {
            null
        }
        val fetchedProfilesDeferred = profileUidsToFetch.map { targetUid ->
            async {
                targetUid to runCatching {
                    parsePublicProfile(firestore.collection(COL_PUBLIC_PROFILES).document(targetUid).get().awaitTask())
                }.getOrNull()
            }
        }
        // 활동 카테고리 상태는 서로 수락된 친구(friendUids)만 조회 (비친구 요청자는 조회하지 않음)
        val fetchedPresencesDeferred = friendUids.map { friendUid ->
            async {
                friendUid to runCatching {
                    parseActivityPresence(
                        firestore.collection(COL_FRIEND_PRESENCE).document(friendUid).get().awaitTask()
                    )
                }.getOrNull()
            }
        }

        val friendships = advancedFriendshipsDeferred.awaitAll()
        val sentKnockTimesByFriendUid = sentKnocksDeferred?.await() ?: emptyMap()
        val fetchedProfiles = fetchedProfilesDeferred.awaitAll().toMap()
        val fetchedPresences = fetchedPresencesDeferred.awaitAll().toMap()
        val myPresence = FriendStreakPolicy.resolveActivePresence(myPresenceDeferred?.await(), nowMs)
        if (myPresence != null) {
            lastPresenceUpdatedAtMs = maxOf(lastPresenceUpdatedAtMs, myPresence.updatedAt)
            FriendActivityPresenceCoordinator.seedPublishedPresence(myPresence)
        }

        val enrichedIncoming = incoming.map { req ->
            val senderProfile = fetchedProfiles[req.fromUid]
            if (senderProfile != null) {
                req.copy(
                    fromName = senderProfile.displayName.ifBlank { req.fromName },
                    fromCharacterId = senderProfile.characterId,
                    fromStreak = senderProfile.currentStreak,
                    fromStampTier = senderProfile.lastStampTier
                )
            } else {
                req
            }
        }

        val favoriteUids = appContextRef?.let { ctx ->
            FriendActivitySharePrefs.getFavoriteFriendUids(ctx, uid)
        } ?: emptySet()

        val viewItems = FriendStreakPolicy.sortFriendViewItems(
            friendships.map { f ->
                val otherUid = if (f.uidA == uid) f.uidB else f.uidA
                FriendStreakPolicy.toViewItem(
                    friendship = f,
                    myUid = uid,
                    friendProfile = fetchedProfiles[otherUid],
                    today = today,
                    activityPresence = FriendStreakPolicy.resolveActivePresence(fetchedPresences[otherUid], nowMs),
                    lastSentKnockAtMs = sentKnockTimesByFriendUid[otherUid],
                    isFavorite = otherUid in favoriteUids
                )
            }
        )

        FriendSocialState(
            isSocialSignedIn = true,
            isLoading = false,
            isBusyAction = false,
            myProfile = myProfile,
            isActivitySharingEnabled = isActivitySharingEnabled,
            isFriendKnockReceiveEnabled = isFriendKnockReceiveEnabled,
            myActivityPresence = myPresence,
            friends = viewItems,
            incomingRequests = enrichedIncoming,
            outgoingRequests = outgoing
        )
    }

    private fun parseFriendKnock(doc: DocumentSnapshot): FriendKnockRecord? {
        if (!doc.exists()) return null
        val fromUid = doc.getString("fromUid") ?: return null
        val toUid = doc.getString("toUid") ?: return null
        val fromName = doc.getString("fromName") ?: "친구"
        val message = doc.getString("message") ?: ""
        val createdAt = doc.getLong("createdAt") ?: return null
        val expiresAtMs = doc.getLong("expiresAtMs") ?: return null
        val consumed = doc.getBoolean("consumed") ?: false
        val consumedAt = doc.getLong("consumedAt")
        return FriendKnockRecord(
            id = doc.id,
            fromUid = fromUid,
            toUid = toUid,
            fromName = fromName,
            message = message,
            createdAt = createdAt,
            expiresAtMs = expiresAtMs,
            consumed = consumed,
            consumedAt = consumedAt
        )
    }

    private fun parseActivityPresence(doc: DocumentSnapshot): FriendActivityPresence? {
        if (!doc.exists()) return null
        val uid = doc.getString("uid") ?: doc.id
        val category = doc.getString("category")
            ?.let { runCatching { FriendActivityCategory.valueOf(it) }.getOrNull() }
            ?: return null
        val startedAtMs = doc.getLong("startedAtMs") ?: return null
        val expiresAtMs = doc.getLong("expiresAtMs") ?: return null
        val updatedAt = doc.getLong("updatedAt") ?: startedAtMs
        return FriendActivityPresence(
            uid = uid,
            category = category,
            startedAtMs = startedAtMs,
            expiresAtMs = expiresAtMs,
            updatedAt = updatedAt
        )
    }

    private fun resolveDisplayName(user: UserProfile?): String {
        val raw = user?.displayName?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore('@')?.trim()?.takeIf { it.isNotBlank() }
            ?: "ITV 사용자"
        return raw.take(30)
    }

    private fun parsePublicProfile(doc: DocumentSnapshot): PublicFriendProfile? {
        if (!doc.exists()) return null
        val uid = doc.getString("uid") ?: doc.id
        val friendCode = doc.getString("friendCode") ?: return null
        val displayName = doc.getString("displayName") ?: "ITV 사용자"
        val characterId = doc.getString("characterId") ?: "puppy"
        val level = (doc.getLong("level") ?: 1L).toInt().coerceIn(1, 999)
        val currentStreak = (doc.getLong("currentStreak") ?: 0L).toInt().coerceAtLeast(0)
        val bestStreak = (doc.getLong("bestStreak") ?: 0L).toInt().coerceAtLeast(0)
        val lastPos = doc.getString("lastPositiveDate")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val lastTier = doc.getString("lastStampTier")?.let { runCatching { DailyHealthTier.valueOf(it) }.getOrNull() }
        val updatedAt = doc.getLong("updatedAt") ?: 0L
        val equippedTitleLevel = doc.getLong("equippedTitleLevel")?.toInt()?.takeIf { it in 1..level }
        val equippedFrameId = doc.getString("equippedFrameId")?.take(30)?.takeIf { it.isNotBlank() }
        return PublicFriendProfile(
            uid = uid,
            friendCode = friendCode,
            displayName = displayName,
            characterId = characterId,
            level = level,
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            lastPositiveDate = lastPos,
            lastStampTier = lastTier,
            updatedAt = updatedAt,
            equippedTitleLevel = equippedTitleLevel,
            equippedFrameId = equippedFrameId
        )
    }

    private fun parseFriendRequest(doc: DocumentSnapshot): FriendRequestItem? {
        if (!doc.exists()) return null
        val fromUid = doc.getString("fromUid") ?: return null
        val toUid = doc.getString("toUid") ?: return null
        val status = doc.getString("status")
            ?.let { runCatching { FriendRequestStatus.valueOf(it) }.getOrNull() }
            ?: return null
        return FriendRequestItem(
            id = doc.id,
            fromUid = fromUid,
            toUid = toUid,
            fromName = doc.getString("fromName") ?: "ITV 사용자",
            fromCharacterId = doc.getString("fromCharacterId") ?: "puppy",
            fromStreak = (doc.getLong("fromStreak") ?: 0L).toInt().coerceAtLeast(0),
            toName = doc.getString("toName") ?: "",
            status = status,
            createdAt = doc.getLong("createdAt") ?: 0L,
            updatedAt = doc.getLong("updatedAt") ?: 0L
        )
    }

    private fun parseFriendship(doc: DocumentSnapshot): FriendshipRecord? {
        if (!doc.exists()) return null
        val uidA = doc.getString("uidA") ?: return null
        val uidB = doc.getString("uidB") ?: return null
        val members = (doc.get("members") as? List<*>)?.mapNotNull { it as? String } ?: listOf(uidA, uidB)
        return FriendshipRecord(
            pairId = doc.id,
            uidA = uidA,
            uidB = uidB,
            members = members,
            friendStreak = (doc.getLong("friendStreak") ?: 0L).toInt().coerceAtLeast(0),
            bestFriendStreak = (doc.getLong("bestFriendStreak") ?: 0L).toInt().coerceAtLeast(0),
            lastJointDate = doc.getString("lastJointDate")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            aLastPositiveDate = doc.getString("aLastPositiveDate")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            bLastPositiveDate = doc.getString("bLastPositiveDate")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            aLastNudgeDate = doc.getString("aLastNudgeDate")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            bLastNudgeDate = doc.getString("bLastNudgeDate")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            aLastNudgeMsg = doc.getString("aLastNudgeMsg"),
            bLastNudgeMsg = doc.getString("bLastNudgeMsg"),
            aLastNudgeAt = doc.getLong("aLastNudgeAt"),
            bLastNudgeAt = doc.getLong("bLastNudgeAt"),
            createdAt = doc.getLong("createdAt") ?: 0L,
            updatedAt = doc.getLong("updatedAt") ?: 0L
        )
    }

    private fun friendlyFirestoreError(err: Throwable): String {
        val msg = err.message.orEmpty()
        return when {
            msg.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "권한 확인에 실패했어요. 다시 로그인하거나 잠시 후 시도해 주세요."
            msg.contains("UNAVAILABLE", ignoreCase = true) || msg.contains("network", ignoreCase = true) ->
                "네트워크 연결을 확인해 주세요."
            else -> msg.ifBlank { "친구 정보를 불러오지 못했어요." }
        }
    }

    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exc ->
            if (cont.isActive) cont.resumeWithException(exc)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
