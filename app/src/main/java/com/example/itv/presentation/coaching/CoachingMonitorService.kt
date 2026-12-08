package com.example.itv.presentation.coaching
import com.example.itv.infrastructure.coaching.InterventionJournal
import com.example.itv.infrastructure.coaching.MissionStats

import com.example.itv.infrastructure.observation.instagram.ReelsProbe
import com.example.itv.infrastructure.observation.youtube.YoutubeProbe
import com.example.itv.infrastructure.observation.accessibility.WritingGuard


import kotlinx.coroutines.*
import com.example.itv.infrastructure.jev.*
import com.example.itv.domain.jev.JevSettings
import com.example.itv.domain.jev.JevContext
import com.example.itv.domain.jev.JevCandidatePolicy
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.*
import android.provider.Settings
import android.view.*
import com.example.itv.domain.coaching.DeveloperStatus
import com.example.itv.domain.coaching.DeveloperSnapshot
import com.example.itv.R
import com.example.itv.application.coaching.*
import com.example.itv.domain.coaching.TestCoachingPolicy
import com.example.itv.domain.coaching.CharacterEscalationTracker
import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.infrastructure.coaching.*
import com.example.itv.infrastructure.sleep.AmbiguousSleepNotificationCoordinator

class CoachingMonitorService : Service() {
    companion object {
        const val ACTION_TRIGGER_TEST = "com.example.itv.TRIGGER_TEST"
        const val ACTION_TRIGGER_FRIEND_KNOCK_TEST = "com.example.itv.TRIGGER_FRIEND_KNOCK_TEST"
        const val ACTION_NOTIFICATION_CHOICE = "com.example.itv.COACHING_NOTIFICATION_CHOICE"
        const val ACTION_NOTIFICATION_SHEET_OPENED = "com.example.itv.COACHING_NOTIFICATION_SHEET_OPENED"
        const val ACTION_NOTIFICATION_DISMISSED = "com.example.itv.COACHING_NOTIFICATION_DISMISSED"
        const val ACTION_BEDTIME_CARE_OUTCOME = "com.example.itv.COACHING_BEDTIME_CARE_OUTCOME"
        const val EXTRA_FORCE_STRONG = "extra_force_strong"
        const val EXTRA_DELAY_MS = "extra_delay_ms"
        const val EXTRA_CUSTOM_REASONS = "extra_custom_reasons"
        const val EXTRA_INTENSITY_OVERRIDE = "extra_intensity_override"
        const val EXTRA_TONE_OVERRIDE = "extra_tone_override"
        const val EXTRA_KNOCK_SENDER_NAME = "extra_knock_sender_name"
        const val EXTRA_OFFER_ID = "extra_offer_id"
        const val EXTRA_CHOICE = "extra_choice"
        const val EXTRA_DURATION_OPTION = "extra_duration_option"
        const val EXTRA_BEDTIME_OUTCOME = "extra_bedtime_outcome"

        @Volatile
        private var instanceRef: java.lang.ref.WeakReference<CoachingMonitorService>? = null

        @Volatile
        private var latestDirectGestureElapsedMs: Long = 0L

        @Volatile
        private var latestDirectGestureWallMs: Long = 0L

        @Volatile
        private var restHudWatchActive: Boolean = false

        /**
         * Zero-allocation fast-path called from WritingGuardService when accessibility guard state changes.
         * Only wakes the service handler when a persistent remaining-rest HUD is actively being tracked.
         */
        fun notifyAccessibilityContextChanged() {
            if (!restHudWatchActive) return
            instanceRef?.get()?.let { service ->
                service.handler.post { service.syncPersistentRestMissionHud() }
            }
        }

        @Volatile
        private var passivePromptVisible: Boolean = false

        /**
         * Zero-allocation fast-path called from WritingGuardService on genuine user gestures
         * (clicks, scrolls, typing, deliberate app switches — never passive system notifications).
         * Avoids posting to the service handler unless the "Are you asleep?" banner is currently showing.
         */
        fun notifyDirectUserInteraction(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
            val nowWallMs = System.currentTimeMillis()
            latestDirectGestureElapsedMs = nowElapsedMs
            latestDirectGestureWallMs = nowWallMs
            if (passivePromptVisible) {
                instanceRef?.get()?.let { service ->
                    service.handler.post { service.onDirectGestureWhilePassivePromptShowing(nowElapsedMs, nowWallMs) }
                }
            }
        }

        fun notifyUserActivity(reason: String) {
            instanceRef?.get()?.let { service ->
                service.handler.post { service.onUserActivity(reason) }
            }
        }

        @Volatile
        private var diagnosticsUiActive: Boolean = false

        fun setDiagnosticsUiActive(active: Boolean) {
            diagnosticsUiActive = active
            if (active) {
                instanceRef?.get()?.let { service ->
                    service.handler.post {
                        if (service.running) {
                            service.ownAppIdleSettled = false
                            service.handler.removeCallbacks(service.tick)
                            service.handler.post(service.tick)
                        }
                    }
                }
            }
        }

        /** Immediately resumes normal 1-second tick cadence when the user leaves ITV for an external app. */
        fun notifyOwnAppExited() {
            instanceRef?.get()?.let { service ->
                service.handler.post {
                    service.ownAppIdleSettled = false
                    if (service.running) {
                        service.handler.removeCallbacks(service.tick)
                        service.handler.post(service.tick)
                    }
                }
            }
        }

        fun triggerTest(
            context: android.content.Context,
            forceStrong: Boolean = false,
            delayMs: Long = 0L,
            customReasons: List<String>? = null,
            intensityOverride: CharacterIntensity? = null,
            toneOverride: com.example.itv.domain.coaching.CoachingTone? = null
        ) {
            val intent = Intent(context, CoachingMonitorService::class.java).apply {
                action = ACTION_TRIGGER_TEST
                putExtra(EXTRA_FORCE_STRONG, forceStrong)
                putExtra(EXTRA_DELAY_MS, delayMs)
                if (!customReasons.isNullOrEmpty()) {
                    putStringArrayListExtra(EXTRA_CUSTOM_REASONS, ArrayList(customReasons))
                }
                if (intensityOverride != null) {
                    putExtra(EXTRA_INTENSITY_OVERRIDE, intensityOverride.name)
                }
                if (toneOverride != null) {
                    putExtra(EXTRA_TONE_OVERRIDE, toneOverride.name)
                }
            }
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun notifyNotificationChoiceSheetOpened(context: android.content.Context) {
            val runningService = instanceRef?.get()
            if (runningService != null) {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    runningService.onNotificationChoiceSheetOpened()
                } else {
                    runningService.handler.post { runningService.onNotificationChoiceSheetOpened() }
                }
                return
            }
            runCatching {
                val intent = Intent(context, CoachingMonitorService::class.java).apply {
                    action = ACTION_NOTIFICATION_SHEET_OPENED
                }
                context.startService(intent)
            }
        }

        fun refreshFriendKnockListener() {
            instanceRef?.get()?.let { service ->
                service.handler.post { service.syncFriendKnockListener() }
            }
        }

        fun triggerTestFriendKnock(
            context: android.content.Context,
            senderName: String = "지은"
        ) {
            val runningService = instanceRef?.get()
            if (runningService != null) {
                runningService.handler.post { runningService.triggerLocalTestFriendKnock(senderName) }
                return
            }
            val intent = Intent(context, CoachingMonitorService::class.java).apply {
                action = ACTION_TRIGGER_FRIEND_KNOCK_TEST
                putExtra(EXTRA_KNOCK_SENDER_NAME, senderName)
            }
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun submitNotificationChoice(
            context: android.content.Context,
            offerId: String,
            choice: String,
            durationOption: com.example.itv.domain.coaching.RestDurationOption? = null,
        ) {
            val runningService = instanceRef?.get()
            if (runningService != null) {
                runningService.handler.post { runningService.handleNotificationChoice(offerId, choice, durationOption) }
                return
            }
            CoachingNotificationOfferBus.clear(offerId)
            runCatching {
                val intent = Intent(context, CoachingMonitorService::class.java).apply {
                    action = ACTION_NOTIFICATION_CHOICE
                    putExtra(EXTRA_OFFER_ID, offerId)
                    putExtra(EXTRA_CHOICE, choice)
                    durationOption?.let { putExtra(EXTRA_DURATION_OPTION, it.name) }
                }
                context.startService(intent)
            }
        }

        fun submitBedtimeCareOutcome(
            context: android.content.Context,
            offerId: String,
            outcome: com.example.itv.domain.sleep.BedtimeChoiceOutcome,
        ) {
            val runningService = instanceRef?.get()
            if (runningService != null) {
                runningService.handler.post { runningService.handleNotificationBedtimeCareOutcome(offerId, outcome) }
                return
            }
            CoachingNotificationOfferBus.clear(offerId)
            runCatching {
                val intent = Intent(context, CoachingMonitorService::class.java).apply {
                    action = ACTION_BEDTIME_CARE_OUTCOME
                    putExtra(EXTRA_OFFER_ID, offerId)
                    putExtra(EXTRA_BEDTIME_OUTCOME, outcome.name)
                }
                context.startService(intent)
            }
        }
    }
    private val jev by lazy { JevRuntime.get(this) }
    private val bedtimeCareController by lazy { com.example.itv.presentation.sleep.BedtimeCareController.getInstance(this) }
    private fun testMode() = CoachingAutoStart.testModeEnabled(this)
    private fun jevMode() = !testMode() && JevFeature.available() && jev.enabled
    private val jevUiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)


    private val journal: AndroidCoachingJournal by lazy { AndroidCoachingJournal(this) }
    private val observer: AndroidCoachingObserver by lazy { AndroidCoachingObserver(this) }
    private val responseController: CoachingResponseController by lazy { CoachingResponseController(journal) }
    private val missionController: TestMissionController by lazy {
        TestMissionController(journal, AndroidMissionHistory(this), object: MissionScheduler {
            override fun cancelStartTimeout() { handler.removeCallbacks(missionStartTimeout) }
            override fun scheduleStartTimeout(delayMs: Long) { handler.postDelayed(missionStartTimeout, delayMs) }
        })
    }
    private val progress: CoachingProgressCoordinator by lazy {
        CoachingProgressCoordinator(responseController, object : CoachingProgressEffects {
            override fun status(value: String) { com.example.itv.composition.CoachingAccess.state(this@CoachingMonitorService, value) }
            override fun hideOffer() {
                if (overlayFactory.isStrong(overlay) && unlocked()) return
                if ((reactionInProgress || puppyInteracting) && unlocked()) return
                if (overlay != null && !observer.snapshot().isActivelyWriting() && unlocked()) return
                removeOverlay()
                nm.cancel(7102)
            }
            override fun showOffer() { showPuppy(transition = false) }
            override fun onRestCompleted() {
                com.example.itv.infrastructure.observation.SessionCategoryTracker.clear()
                resetPreInterventionSession()
                suppressedJevAllSessionId = null
                escalationTracker.reset()
                nightGentleAlertFired = false
                nightBedtimeCarePending = false
                deferredImmersionBannerTracker.resetAll()
                bedtimeSnoozeTracker.reset()
                if (jevMode()) {
                    jev.resetProbability("CONFIRMED_NATURAL_REST")
                }
            }
        })
    }
    private val overlayFactory: CoachingOverlayFactory by lazy { CoachingOverlayFactory(this) }
    private val escalationTracker = CharacterEscalationTracker()
    private var retryPending=false
    private var retryVisible=false
    private var offerFromJev=false
    private var missionFromJev=false
    private var lastJevMode: Boolean? = null
    private var missionJevSettings: JevSettings?=null
    private var missionJevContext: JevContext?=null
    private var lastOfferedIntensity: CharacterIntensity? = null
    private var activeMissionIntensity: CharacterIntensity? = null
    private var preInterventionTriggeredInSession = false
    private var preInterventionShownAtElapsed = 0L
    private var darkUsageAccumulatedMs = 0L
    private var brightAmbientHoldMs = 0L
    private var lastDarkTickElapsed: Long? = null
    private var offerIsPreIntervention = false
    private var offerIsFriendKnock = false
    private var activeFriendKnockSenderName: String? = null
    private var friendKnockListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var friendKnockListenerUid: String? = null
    private var friendKnockAuthListener: com.google.firebase.auth.FirebaseAuth.AuthStateListener? = null
    private var pendingFriendKnock: com.example.itv.domain.social.FriendKnockRecord? = null
    private val handledFriendKnockKeys = LinkedHashSet<String>()
    private var screenOffSinceWallMs: Long? = null
    private var lastUnlockedElapsed: Long = 0L
    private var suppressedJevAllSessionId: String? = null
    private var persistentRestHudActive: Boolean = false
    private var persistentRestHudHiddenForContext: Boolean = false
    private var persistentRestHudRec: com.example.itv.domain.coaching.RestRecommendation? = null
    private var persistentRestHudLandscape: Boolean? = null

    private fun clearPersistentRestHudState() {
        persistentRestHudActive = false
        persistentRestHudHiddenForContext = false
        persistentRestHudRec = null
        persistentRestHudLandscape = null
        restHudWatchActive = false
        overlayFactory.dismissMissionCountdownHud()
    }

    private fun markSessionSuppressed() {
        responseController.suppressed = true
        suppressedJevAllSessionId = if (jevMode()) jev.sessionState("ALL")?.id else null
    }

    private fun syncJevSessionSuppressionExpiry() {
        if (!jevMode() || !responseController.suppressed) {
            suppressedJevAllSessionId = null
            return
        }
        // 휴식 미션 진행 중이나 취침 케어/10분 미루기 중에는 억제를 자동 해제하지 않음
        if (missionController.state.id != null || bedtimeCareController.isDialogShowing() || bedtimeSnoozeTracker.isActive()) {
            return
        }
        val currentAllId = jev.sessionState("ALL")?.id ?: return
        val trackedId = suppressedJevAllSessionId
        if (trackedId == null) {
            if (!jev.getAppSuppressionInfo("ALL").isSuppressed) {
                suppressedJevAllSessionId = currentAllId
            }
            return
        }
        if (trackedId != currentAllId) {
            suppressedJevAllSessionId = null
            responseController.suppressed = false
            responseController.retryAt = null
            nightGentleAlertFired = false
            nightBedtimeCarePending = false
            resetPreInterventionSession()
        }
    }

    private fun resetPreInterventionSession() {
        preInterventionTriggeredInSession = false
        preInterventionShownAtElapsed = 0L
        darkUsageAccumulatedMs = 0L
        brightAmbientHoldMs = 0L
        lastDarkTickElapsed = null
        offerIsPreIntervention = false
    }

    /**
     * 자동 상황별 개입 강도:
     * - 사전 개입(약하게): 취침 전/경과 암실·어두운 환경에서 [ContextualPreInterventionPolicy]가 자동 실행
     * - 본 개입(보통): 기본 개입 강도
     * - 자동 격상(강하게): '나중에'/무응답 연속 2회 이상 시 [CharacterEscalationTracker]가 자동 격상
     */
    private fun getEffectiveIntensity(): CharacterIntensity {
        return escalationTracker.resolveEffectiveIntensity(CharacterIntensity.NORMAL)
    }
    private fun reminderText(ms: Long): String {
        val sec = ms / 1000L
        return if (sec % 60L == 0L) "${sec / 60L}분" else "${sec}초"
    }
    private fun shouldShowLateWakeOption(
        ambient: com.example.itv.infrastructure.observation.AmbientSnapshot
    ): Boolean {
        if (ambient.isBedtimeCareSkippedTonight || ambient.tonightOverrideLabel != null) return false
        return ambient.bedtimePhase == com.example.itv.infrastructure.observation.BedtimePhase.APPROACHING ||
            ambient.bedtimePhase == com.example.itv.infrastructure.observation.BedtimePhase.PAST_BEDTIME
    }

    private fun onChoice(title: String, @Suppress("UNUSED_PARAMETER") message: String) {
        if(reactionInProgress)return
        if (title == CoachingOverlayFactory.LATE_WAKE_TOMORROW_CHOICE) {
            handler.removeCallbacks(offerTimeout)
            val activeId = responseController.offerId ?: ("late-" + java.util.UUID.randomUUID().toString().take(4))
            val isJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
            if (isJev) {
                jev.respond("LATER")
            }
            offerIsPreIntervention = false
            offerIsFriendKnock = false
            responseController.offered = false
            responseController.offerId = null
            responseController.retryAt = null
            activeMissionIntensity = null
            currentRecommendation = null
            missionController.state.clear()
            removeOverlay()
            clearNotificationOffer()
            InterventionJournal.add(this, activeId, "내일 늦게 일어나요 선택 · 오늘 밤 취침 기준 1회 조정 창 열림")
            val isDarkRoom = com.example.itv.infrastructure.observation.LightAndBrightnessTracker
                .getInstance(this).snapshot.value.isEffectiveDarkRoom == true
            bedtimeCareController.showLateWakeDeferDialog(
                containerHost = null,
                isDarkRoom = isDarkRoom,
                onBack = null,
                onConfirmed = {
                    com.example.itv.composition.CoachingAccess.state(this, "오늘 밤 취침 기준 1회 조정 완료")
                }
            )
            return
        }
        if(retryVisible) {
            if(!isRestMissionFailure && missionFromJev && !canContinueJevRetry()) { removeOverlay();return }
            when (title) {
                "쉬기" -> {
                    val activeIncompleteMission = missionController.state.id != null && !missionController.state.pending
                    if (activeIncompleteMission) {
                        if (missionController.state.requireFacedown || currentRecommendation?.isFacedownRequired == true) {
                            val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
                            tracker.onFacedownDetectedWhileScreenOn = {
                                com.example.itv.infrastructure.observation.accessibility.WritingGuardService.lockScreen()
                            }
                            tracker.startFacedownMonitoring()
                        }
                    } else {
                        val retryId = missionController.state.id ?: java.util.UUID.randomUUID().toString().take(8)
                        startRestMission(retryId, rewardEligible = true, deferStartTimeout = overlay != null)
                    }
                    selectedAnimation("쉬기") {
                        removeOverlay(); clearNotificationOffer()
                        missionController.refreshStartDeadline(SystemClock.elapsedRealtime(), missionFromJev)
                    }
                    com.example.itv.composition.CoachingAccess.state(this, "$title 선택 · 충분한 휴식 전까지 재제안 안 함")
                }
                "나중에" -> {
                    escalationTracker.recordResistance()
                    val delayMs = TestCoachingPolicy.reminderMs(missionFromJev)
                    responseController.suppressed = false
                    responseController.offered = false
                    responseController.retryAt = SystemClock.elapsedRealtime() + delayMs
                    selectedAnimation("나중에") { removeOverlay(); clearNotificationOffer() }
                    com.example.itv.composition.CoachingAccess.state(this, "나중에 선택 · ${reminderText(delayMs)} 뒤 조건 재확인")
                }
                CoachingOverlayFactory.AUTO_DISMISS_CHOICE -> {
                    retryVisible = false
                    removeOverlay(); clearNotificationOffer()
                    com.example.itv.composition.CoachingAccess.state(this, "약한 재안내 자동 퇴장")
                }
                "닫기", "계속하기" -> {
                    handler.removeCallbacks(offerTimeout)
                    handler.removeCallbacks(missionResumeTimeout)
                    cancelRetryOfferTimeout()
                    clearPersistentRestHudState()
                    com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).stopFacedownMonitoring()
                    missionController.cancelByUser("$title 선택 · 미완료 휴식 미션 종료")
                    isRestMissionFailure = false
                    retryPending = false
                    activeMissionIntensity = null
                    currentRecommendation = null
                    markSessionSuppressed()
                    responseController.retryAt = null
                    if (missionFromJev && JevFeature.available()) {
                        if (jev.hasActiveOffer()) jev.respond("DISMISS")
                        else jev.suppressCurrentSession("RETRY_DISMISS")
                    }
                    val dismissResult = recordRealCoachingDismiss()
                    val dismissSubline = com.example.itv.domain.coaching.DailyDismissPolicy.dropReactionSubline(dismissResult)
                    selectedAnimation(
                        title = "닫기",
                        dismissSubline = dismissSubline,
                        dismissIsAlert = !dismissResult.wasFree
                    ) { removeOverlay(); clearNotificationOffer() }
                    com.example.itv.composition.CoachingAccess.state(this, "$title 선택 · $dismissSubline")
                }
            }
            return
        }
        if (offerIsFriendKnock) {
            val knockOfferId = responseController.offerId ?: ("knock-" + java.util.UUID.randomUUID().toString().take(4))
            val sender = activeFriendKnockSenderName ?: "친구"
            offerIsFriendKnock = false
            activeFriendKnockSenderName = null
            handler.removeCallbacks(offerTimeout)
            if (title == "쉬기") {
                missionFromJev = false
                missionJevSettings = null
                missionJevContext = null
                responseController.offered = false
                responseController.offerId = null
                startRestMission(knockOfferId, rewardEligible = true, forceGentle = true, deferStartTimeout = overlay != null)
                selectedAnimation("쉬기") {
                    removeOverlay(); clearNotificationOffer()
                    missionController.refreshStartDeadline(SystemClock.elapsedRealtime(), false)
                }
                com.example.itv.composition.CoachingAccess.state(this, "${sender}님 똑똑 · 쉬기 선택 (휴식 미션 시작)")
            } else {
                // 친구 '똑똑' 사전 개입은 일반 사전 개입·저항 횟수(2회 무시 격상)·억제 상태와 완전히 별개로 동작합니다.
                responseController.offered = false
                responseController.offerId = null
                removeOverlay(); clearNotificationOffer()
                com.example.itv.composition.CoachingAccess.state(this, "${sender}님 똑똑 종료 · 일반 개입·격상에 영향 없음")
            }
            return
        }
        if (offerIsPreIntervention) {
            val preId = responseController.offerId ?: ("pre-" + java.util.UUID.randomUUID().toString().take(4))
            offerIsPreIntervention = false
            handler.removeCallbacks(offerTimeout)
            if (title == "쉬기") {
                missionFromJev = false
                missionJevSettings = null
                missionJevContext = null
                markSessionSuppressed()
                responseController.offered = false
                responseController.offerId = null
                responseController.retryAt = null
                startRestMission(preId, deferStartTimeout = overlay != null)
                selectedAnimation("쉬기") {
                    removeOverlay(); clearNotificationOffer()
                    missionController.refreshStartDeadline(SystemClock.elapsedRealtime(), false)
                }
                com.example.itv.composition.CoachingAccess.state(this, "사전 개입 쉬기 선택 · 휴식 미션 시작")
            } else {
                // 약한 사전 개입은 6초 자동 퇴장 시 저항 횟수/억제/보류를 걸지 않고, 계속 시청 시 본 개입(취침 케어 등)으로 이어지도록 둡니다.
                responseController.offered = false
                responseController.offerId = null
                removeOverlay(); clearNotificationOffer()
                com.example.itv.composition.CoachingAccess.state(this, "사전 개입 완료 · 계속 사용 시 본 개입 진행")
            }
            return
        }
        if (title == CoachingOverlayFactory.AUTO_DISMISS_CHOICE) {
            handler.removeCallbacks(offerTimeout)
            val isJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
            if (isJev) {
                jev.respond("NO_RESPONSE")
            }
            finishOffer("약하게 개입 자동 퇴장")
            responseController.offered = false
            activeMissionIntensity = null
            currentRecommendation = null
            missionController.state.clear()
            removeOverlay(); clearNotificationOffer()
            com.example.itv.composition.CoachingAccess.state(this, "약한 개입 자동 퇴장")
            return
        }
        val selectedId = responseController.offerId ?: return
        val isJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
        val reminderMs = TestCoachingPolicy.reminderMs(isJev)
        val outcome = responseController.choose(title, SystemClock.elapsedRealtime(), reminderMs)
        isRestMissionFailure = false
        if (isJev && outcome !in setOf(ResponseOutcome.IGNORED, ResponseOutcome.EXPIRED)) {
            jev.respond(when (outcome) {
                ResponseOutcome.REST -> "REST"
                ResponseOutcome.LATER -> "LATER"
                else -> "DISMISS"
            })
            if (outcome == ResponseOutcome.LATER) responseController.retryAt = SystemClock.elapsedRealtime() + reminderMs
        }
        when (outcome) {
            ResponseOutcome.IGNORED -> return
            ResponseOutcome.EXPIRED -> { offerTimeout.run(); return }
            ResponseOutcome.REST -> {
                handler.removeCallbacks(offerTimeout)
                missionFromJev=isJev
                missionJevSettings=if(isJev)jev.store.settings.value else null
                missionJevContext=if(isJev)jev.state.value.context else null
                startRestMission(selectedId, deferStartTimeout = overlay != null)
                selectedAnimation("쉬기") {
                    removeOverlay(); clearNotificationOffer()
                    missionController.refreshStartDeadline(SystemClock.elapsedRealtime(), missionFromJev)
                }
                com.example.itv.composition.CoachingAccess.state(this, "$title 선택 · 충분한 휴식 전까지 재제안 안 함")
            }
            ResponseOutcome.LATER -> {
                handler.removeCallbacks(offerTimeout)
                escalationTracker.recordResistance()
                activeMissionIntensity = null
                currentRecommendation = null
                missionController.state.clear()
                selectedAnimation("나중에") { removeOverlay(); clearNotificationOffer() }
                com.example.itv.composition.CoachingAccess.state(this, "나중에 선택 · ${reminderText(reminderMs)} 뒤 조건 재확인")
            }
            ResponseOutcome.DISMISS -> {
                handler.removeCallbacks(offerTimeout)
                markSessionSuppressed()
                activeMissionIntensity = null
                currentRecommendation = null
                currentDurationOptions = emptyMap()
                missionController.state.clear()
                val dismissResult = recordRealCoachingDismiss()
                val dismissSubline = com.example.itv.domain.coaching.DailyDismissPolicy.dropReactionSubline(dismissResult)
                selectedAnimation(
                    title = "닫기",
                    dismissSubline = dismissSubline,
                    dismissIsAlert = !dismissResult.wasFree
                ) { removeOverlay(); clearNotificationOffer() }
                com.example.itv.composition.CoachingAccess.state(this, "$title 선택 · $dismissSubline")
            }
        }
        // Feedback waits until the reaction windows and any rest mission have finished.
    }

    private var currentRecommendation: com.example.itv.domain.coaching.RestRecommendation? = null
    private var currentDurationOptions: Map<com.example.itv.domain.coaching.RestDurationOption, com.example.itv.domain.coaching.RestRecommendation> = emptyMap()
    private var selectedDurationOption: com.example.itv.domain.coaching.RestDurationOption =
        com.example.itv.domain.coaching.RestDurationOption.QUICK_30S

    private fun prepareDurationOptions(
        ambient: com.example.itv.infrastructure.observation.AmbientSnapshot,
        posture: com.example.itv.domain.coaching.UserPosture = ambient.posture,
        isStrong: Boolean,
        shortformAppName: String? = null
    ): com.example.itv.domain.coaching.RestRecommendation {
        val missionContext = buildMissionSelectionContext(ambient, posture, shortformAppName)
        val options = com.example.itv.domain.coaching.RestMissionCatalog.pickOptionsByDuration(
            posture = posture,
            isStrong = isStrong,
            context = missionContext
        )
        val defaultOption = com.example.itv.domain.coaching.RestDurationOption.defaultForUsage(usageClock.usedMs)
        currentDurationOptions = options
        selectedDurationOption = defaultOption
        val rec = options[defaultOption]
            ?: options.values.firstOrNull()
            ?: com.example.itv.domain.coaching.RestMissionCatalog.pick(
                posture = posture,
                isStrong = isStrong,
                context = missionContext,
                durationOption = defaultOption,
                recordCooldown = false
            )
        currentRecommendation = rec
        return rec
    }

    private fun buildMissionSelectionContext(
        ambient: com.example.itv.infrastructure.observation.AmbientSnapshot,
        posture: com.example.itv.domain.coaching.UserPosture = ambient.posture,
        shortformAppName: String? = null
    ): com.example.itv.domain.coaching.MissionSelectionContext {
        val genSnapshot = com.example.itv.infrastructure.observation.GeneralAppTracker.snapshot.value
        val isGame = genSnapshot.category == com.example.itv.infrastructure.observation.InferredAppCategory.GAME ||
            genSnapshot.gamePhase != com.example.itv.infrastructure.observation.GamePhase.NONE
        val isShortsOrReels = shortformAppName != null ||
            YoutubeProbe.screenState() == 1 ||
            ReelsProbe.screenState() == 1
        val isLongform = com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyWatchingLongform()
        val isDarkOrBedtime = ambient.isBedtimeCandidate || ambient.effectiveDarkRoom

        return com.example.itv.domain.coaching.MissionSelectionContext(
            appCategory = genSnapshot.category,
            isShortform = isShortsOrReels,
            isLongform = isLongform,
            isGame = isGame,
            isStationary = ambient.isStationary,
            isDarkOrBedtime = isDarkOrBedtime,
            continuousUsedMs = usageClock.usedMs,
            currentHour = java.time.LocalTime.now().hour,
            posture = posture
        )
    }

    private fun startRestMission(
        id: String,
        rewardEligible: Boolean = true,
        forceGentle: Boolean = false,
        deferStartTimeout: Boolean = false
    ) {
        val isManualTestOffer = id.startsWith("test-") || id.startsWith("knock-test-")
        if ((!running && !isManualTestOffer) || !com.example.itv.composition.CoachingAccess.ready(this)) return
        val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
        val posture = tracker.currentPosture()
        val isStrong = if (forceGentle) {
            false
        } else {
            activeMissionIntensity == CharacterIntensity.STRONG ||
                lastOfferedIntensity == CharacterIntensity.STRONG ||
                missionController.state.isStrong ||
                currentRecommendation?.isFacedownRequired == true ||
                (getEffectiveIntensity() == CharacterIntensity.STRONG)
        }
        val effectiveIntensity = when {
            forceGentle -> CharacterIntensity.GENTLE
            isStrong -> CharacterIntensity.STRONG
            else -> getEffectiveIntensity()
        }
        activeMissionIntensity = effectiveIntensity
        if (!forceGentle) {
            lastOfferedIntensity = effectiveIntensity
        }
        if (currentDurationOptions.isEmpty() || currentDurationOptions.values.any { it.isFacedownRequired != isStrong }) {
            prepareDurationOptions(tracker.snapshot.value, posture, isStrong = isStrong)
        }
        val chosenOption = selectedDurationOption
        val rec = currentDurationOptions[chosenOption]
            ?: currentRecommendation
            ?: prepareDurationOptions(tracker.snapshot.value, posture, isStrong = isStrong)
        currentRecommendation = rec
        com.example.itv.domain.coaching.MissionCooldownTracker.record(rec.title)
        if (rec.isFacedownRequired) {
            tracker.onFacedownDetectedWhileScreenOn = {
                com.example.itv.infrastructure.observation.accessibility.WritingGuardService.lockScreen()
            }
            tracker.startFacedownMonitoring()
        }
        val calculatedRestMs = chosenOption.durationMs(useTestMode = testMode())
        missionController.begin(
            id = id,
            now = SystemClock.elapsedRealtime(),
            isJev = missionFromJev,
            requireFacedown = rec.isFacedownRequired,
            isStrong = isStrong,
            continuousUsedMs = usageClock.usedMs,
            customRestMs = calculatedRestMs,
            rewardEligible = rewardEligible,
            deferStartTimeout = deferStartTimeout,
            durationOption = chosenOption
        )
    }
    /**
     * 강한 개입 표시 중 사용자가 '쉬기'를 누르지 않고 화면만 꺼버린 경우,
     * 개입이 사라져 우회되는 것을 막기 위해 보상 미지급(rewardEligible = false) 조건으로
     * 자동 휴식 측정을 시작합니다.
     */
    private fun autoStartStrongMissionOnScreenOff() {
        if (missionController.state.id != null) return
        val currentOverlay = overlay ?: return
        if (!overlayFactory.isStrong(currentOverlay)) return

        val autoId = responseController.offerId ?: java.util.UUID.randomUUID().toString().take(8)
        val isJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
        if (isJev) {
            jev.respond("REST")
        }
        handler.removeCallbacks(offerTimeout)
        missionFromJev = isJev
        missionJevSettings = if (isJev) jev.store.settings.value else null
        missionJevContext = if (isJev) jev.state.value.context else null

        // 이후 removeOverlay()가 제안을 CANCELLED 처리하지 않도록 제안 상태를 먼저 정리합니다.
        markSessionSuppressed()
        responseController.offered = false
        responseController.offerId = null
        responseController.deadline = 0L
        responseController.retryAt = null
        offerFromJev = false
        nm.cancel(7102)

        startRestMission(autoId, rewardEligible = false)
        com.example.itv.composition.CoachingAccess.state(
            this,
            "강한 개입 중 화면 꺼짐 · 자동 휴식 측정 시작 (미션 미수락 · 보상 미지급)"
        )
    }
    private fun handleStrongOverlayWhenLocked() {
        autoStartStrongMissionOnScreenOff()
        if (!pm.isInteractive) {
            missionScreenOff()
        } else if (missionController.state.id != null && !missionController.state.pending && missionController.state.offAt == null) {
            retryPending = true
            isRestMissionFailure = true
        }
        removeOverlay()
    }
    private fun canContinueJevRetry(): Boolean {
        val original=missionJevContext ?: return false
        val settings=missionJevSettings ?: return false
        val now=SystemClock.elapsedRealtime()
        val currentFg=JevObservationHub.foregroundPackage
        val sameForeground=(currentFg==original.packageName || JevObservationHub.isTransientSystemPackage(currentFg)) && now-JevObservationHub.checkedAt in 0..1500
        val currentContext=(jev.state.value.context ?: original.takeIf { sameForeground })?.let {
            if(sameForeground && it.packageName==original.packageName && it.sessionId==original.sessionId) it.copy(quality="VALID") else it
        }
        val isWriting = observer.snapshot().isActivelyWriting()
        return jevMode() && jev.store.tokenConfigured.value && !isWriting &&
            sameForeground &&
            JevCandidatePolicy.canContinueDisplayed(settings.revision,jev.store.settings.value,original,currentContext)
    }
    private fun recordRealCoachingDismiss(): com.example.itv.domain.coaching.DailyDismissRecordResult {
        val result = com.example.itv.infrastructure.coaching.DailyDismissStore.getInstance(this).recordDismiss()
        com.example.itv.infrastructure.storage.CalendarHealthLoader.clearCache()
        return result
    }

    private var reactionInProgress=false
    private fun selectedAnimation(
        title: String,
        dismissSubline: String? = null,
        dismissIsAlert: Boolean = false,
        finished: () -> Unit
    ) {
        val root = overlay
        if (root == null) {
            finished()
            return
        }
        if(reactionInProgress)return
        reactionInProgress=true
        overlayFactory.disableControls(root)
        val useJev=if(retryVisible)missionFromJev else offerFromJev
        val reminderSec=TestCoachingPolicy.reminderMs(useJev)/1000L
        val prepSec=TestCoachingPolicy.missionStartMs(useJev)/1000L
        val restMs = if (title == "쉬기" && missionController.state.id != null) {
            missionController.state.remainingRestMs.takeIf { it > 0L } ?: missionController.state.requiredRestMs
        } else {
            selectedDurationOption.durationMs(useTestMode = testMode())
        }
        val restSec = restMs / 1000L
        val allowPicker = title == "쉬기" && !retryVisible && currentDurationOptions.isNotEmpty()
        overlayFactory.playReaction(
            root = root,
            title = title,
            reminderSeconds = reminderSec,
            prepareSeconds = prepSec,
            restSeconds = restSec,
            recommendation = currentRecommendation,
            dismissSubline = dismissSubline,
            dismissIsAlert = dismissIsAlert,
            durationOptions = if (allowPicker) currentDurationOptions else emptyMap(),
            initialDurationOption = selectedDurationOption,
            useTestModeDurations = testMode(),
            onDurationOptionChanged = if (allowPicker) { option, chosenRec ->
                selectedDurationOption = option
                currentRecommendation = chosenRec
                com.example.itv.domain.coaching.MissionCooldownTracker.record(chosenRec.title)
                val updatedRestMs = option.durationMs(useTestMode = testMode())
                missionController.updateSelectedDuration(option, updatedRestMs)
                com.example.itv.composition.CoachingAccess.state(
                    this,
                    "휴식 시간 ${option.displayLabel(testMode())} 선택 · ${chosenRec.title}"
                )
            } else null
        ) {
            if(overlay===root && running) {
                reactionInProgress=false
                finished()
            }
        }
    }

    private var isRestMissionFailure = false
    private var closingCause = "표시 중단 · 안전 보호/화면 전환"
    private val missionStartTimeout: Runnable = Runnable { onMissionStartTimeout() }
    private fun onMissionStartTimeout() {
        if (missionController.state.id != null && !missionController.state.started && !missionController.state.pending) {
            if (!pm.isInteractive) missionScreenOff()
            val isStrong = missionController.state.isStrong || missionController.state.requireFacedown
            if (!isStrong) {
                // 약한/보통 개입: 준비 시간 만료 시 미션 시작 실패 처리
                if (!missionController.state.started) failMissionStart()
            }
            // 강한 개입: 사용자가 휴식을 완료하기 전까지는 미션 창이 자동으로 닫히거나 취소되지 않고 유지됨
        }
    }
    private val missionResumeTimeout: Runnable = Runnable { onMissionResumeTimeout() }
    private fun onMissionResumeTimeout() {
        if (missionController.state.id != null && missionController.state.offAt == null && !missionController.state.pending) {
            if (!pm.isInteractive) missionScreenOff()
            val isStrong = missionController.state.isStrong || missionController.state.requireFacedown
            if (!isStrong) {
                // 약한/보통 개입: 재개 준비 시간(카운트다운 HUD) 만료 시 HUD 종료 및 재개 실패 처리
                overlayFactory.dismissMissionCountdownHud()
                com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).stopFacedownMonitoring()
                missionController.failResume()
                retryPending = true
                isRestMissionFailure = true
                checkRetry(transition = true)
            }
            // 강한 개입: 사용자가 휴식을 완료하기 전까지는 미션 창이 자동으로 닫히거나 취소되지 않고 유지됨
        }
    }
    private fun failMissionStart() {
        overlayFactory.dismissMissionCountdownHud()
        val failed = missionController.state.id != null && !missionController.state.started && !missionController.state.pending
        if (failed) {
            com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).stopFacedownMonitoring()
        }
        missionController.failStart()
        if (failed) {
            retryPending = true
            isRestMissionFailure = true
            checkRetry(transition = true)
        }
    }
    private fun checkRetry(transition: Boolean = false) {
        if (!retryPending || !running) return
        if (!isRestMissionFailure && missionFromJev && !canContinueJevRetry()) { retryPending = false; return }
        val inActiveRest = missionController.state.id != null && (missionController.state.offAt != null || missionController.state.pending)
        if (overlay != null || activeNotificationOfferId != null || completionView != null || inActiveRest || !unlocked()) return
        val notificationOnly = isNotificationOnlyActive()
        if (!com.example.itv.composition.CoachingAccess.ready(this)) return
        if (!notificationOnly && !Settings.canDrawOverlays(this)) return
        if (isInActivePhoneOrVoipCall()) return
        val currentFgForRetry = if (WritingGuard.inAppForeground) packageName else JevObservationHub.foregroundPackage
        if (com.example.itv.infrastructure.observation.GeneralAppTracker.isFinancialPackage(currentFgForRetry)) return
        if (JevSettings.isDocumentOrMessagingPackage(currentFgForRetry)) return
        val retryObs = observer.snapshot()
        if (retryObs.isActivelyWriting()) return
        val blockReason = WritingGuard.blockReason()
        if (blockReason != null && (!isRestMissionFailure || isAccessibilityProtectedReason(blockReason))) return
        val inVideo = ReelsProbe.screenState() == 1 ||
            YoutubeProbe.screenState() == 1 ||
            com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyInShortsOrComments() ||
            com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyWatchingLongform() ||
            com.example.itv.infrastructure.observation.instagram.InstagramTracker.isActivelyInReelsCommentsOrStory() ||
            com.example.itv.infrastructure.observation.GeneralAppTracker.isInterventionDeferredOrBlocked(JevObservationHub.foregroundPackage)
        if (!isRestMissionFailure && !transition && inVideo) return
        val isStrong = activeMissionIntensity == CharacterIntensity.STRONG ||
            missionController.state.isStrong ||
            lastOfferedIntensity == CharacterIntensity.STRONG ||
            currentRecommendation?.isFacedownRequired == true ||
            missionController.state.requireFacedown ||
            getEffectiveIntensity() == CharacterIntensity.STRONG
        if (isLandscapeNow() && !isStrong) {
            landscapeDeferred = true
            return
        }
        landscapeDeferred = false
        val effectiveIntensity = if (isStrong) CharacterIntensity.STRONG else getEffectiveIntensity()
        activeMissionIntensity = effectiveIntensity
        lastOfferedIntensity = effectiveIntensity
        val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
        val posture = tracker.currentPosture()
        val missionContext = buildMissionSelectionContext(tracker.snapshot.value, posture)
        val rec = currentRecommendation ?: com.example.itv.domain.coaching.RestMissionCatalog.pick(
            posture,
            isStrong,
            missionContext
        ).also { currentRecommendation = it }
        val remainingSec = ((missionController.state.remainingRestMs + 999L) / 1000L).takeIf { it > 0L }
        if (notificationOnly) {
            val retryId = missionController.state.id ?: ("retry-" + java.util.UUID.randomUUID().toString().take(4))
            val coachingSettings = com.example.itv.infrastructure.coaching.UserCoachingSettingsStore.getInstance(this).loadSettings()
            retryVisible = true
            retryPending = false
            displayedPackage = if (isRestMissionFailure) null else JevObservationHub.foregroundPackage
            postNotificationCoachingOffer(
                offerId = retryId,
                reasons = listOf("아직 휴식 시간이 남아 있어요"),
                recommendation = rec,
                tone = coachingSettings.tone,
                intensity = effectiveIntensity,
                isRetry = true,
                remainingRestSeconds = remainingSec,
                prepareSeconds = 10L,
                requiredRestSeconds = remainingSec ?: (TestCoachingPolicy.calculateRestMs(missionFromJev, usageClock.usedMs) / 1000L),
            )
            handler.removeCallbacks(offerTimeout)
            handler.postDelayed(offerTimeout, 60_000L)
            return
        }
        val (root, params) = overlayFactory.retryOffer(
            ::onChoice,
            intensityOverride = effectiveIntensity,
            recommendation = rec,
            remainingRestSeconds = remainingSec,
            prepareSeconds = 10L
        )
        try {
            wm.addView(root, params); overlay = root; retryVisible = true
            displayedPackage = if (isRestMissionFailure) null else JevObservationHub.foregroundPackage
            overlayFactory.attachControls(
                root = root,
                onInteraction = { isInteracting ->
                    onPuppyInteractionStateChanged(isInteracting)
                }
            )
            retryPending = false
            if (isStrong || rec.isFacedownRequired) {
                val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
                tracker.onFacedownDetectedWhileScreenOn = {
                    handler.post {
                        val locked = com.example.itv.infrastructure.observation.accessibility.WritingGuardService.lockScreen()
                        if (!locked) {
                            android.widget.Toast.makeText(
                            applicationContext,
                            com.example.itv.presentation.components.ItvFeedbackCopy.FACEDOWN_DETECTED_LOCK_FALLBACK,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        }
                    }
                }
                tracker.startFacedownMonitoring()
            }
            scheduleRetryOfferTimeout(root)
        } catch (_: Exception) { retryVisible = false; removeOverlay() }
    }
    private var retryOfferTimeout: Runnable? = null
    private fun cancelRetryOfferTimeout() {
        retryOfferTimeout?.let { handler.removeCallbacks(it) }
        retryOfferTimeout = null
    }
    private fun scheduleRetryOfferTimeout(targetRoot: View) {
        cancelRetryOfferTimeout()
        val runnable = Runnable {
            if (overlay === targetRoot && retryVisible) {
                if (puppyInteracting || reactionInProgress) return@Runnable
                if (overlayFactory.isStrong(overlay) && unlocked()) {
                    escalationTracker.recordResistance()
                } else {
                    escalationTracker.recordResistance(); retryVisible = false; removeOverlay()
                }
            }
        }
        retryOfferTimeout = runnable
        handler.postDelayed(runnable, 45_000L)
    }
    private var completionView: View? = null
    private val offerTimeout: Runnable = Runnable {
        if (puppyInteracting || reactionInProgress) return@Runnable
        if (responseController.offerId != null && (overlay != null || activeNotificationOfferId != null)) {
            if (offerIsFriendKnock || offerIsPreIntervention) {
                val wasKnock = offerIsFriendKnock
                offerIsFriendKnock = false
                offerIsPreIntervention = false
                activeFriendKnockSenderName = null
                responseController.offered = false
                responseController.offerId = null
                removeOverlay(); clearNotificationOffer()
                com.example.itv.composition.CoachingAccess.state(
                    this,
                    if (wasKnock) "친구 똑똑 종료 · 일반 개입·격상에 영향 없음"
                    else "사전 개입 종료 · 계속 사용 시 본 개입 진행"
                )
                return@Runnable
            }
            val isStrong = overlay != null && overlayFactory.isStrong(overlay)
            if (isStrong && unlocked()) {
                escalationTracker.recordResistance()
                val isJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
                val reminderMs = TestCoachingPolicy.reminderMs(isJev)
                handler.postDelayed(offerTimeout, reminderMs)
                return@Runnable
            }
            val isJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
            val responseMs = TestCoachingPolicy.responseMs(isJev)
            val reminderMs = TestCoachingPolicy.reminderMs(isJev)
            if (isJev) jev.respond("NO_RESPONSE")
            responseController.timeout(SystemClock.elapsedRealtime(), responseMs, reminderMs)
            if (isJev) responseController.retryAt = SystemClock.elapsedRealtime() + reminderMs
            escalationTracker.recordResistance()
            removeOverlay(); clearNotificationOffer()
            com.example.itv.composition.CoachingAccess.state(this, "무응답 · ${reminderText(reminderMs)} 뒤 조건 재확인")
        } else if (retryVisible && activeNotificationOfferId != null) {
            escalationTracker.recordResistance()
            retryVisible = false
            clearNotificationOffer()
        }
    }
    private fun finishOffer(outcome: String) {
        responseController.finish(outcome)
        handler.removeCallbacks(offerTimeout)
    }
    private fun missionScreenOff() {
        handler.removeCallbacks(missionResumeTimeout)
        clearPersistentRestHudState()
        if (missionController.state.id != null && !missionController.state.pending && missionController.state.offAt == null) {
            if (missionController.state.requireFacedown || currentRecommendation?.isFacedownRequired == true) {
                com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).onMissionScreenOff()
            }
        }
        missionController.screenOff(SystemClock.elapsedRealtime())
    }

    private fun isAccessibilityProtectedReason(reason: String?): Boolean {
        if (reason.isNullOrBlank()) return false
        return reason.contains("키보드") ||
            reason.contains("입력란") ||
            reason.contains("포커스") ||
            reason.contains("메신저") ||
            reason.contains("문서") ||
            reason.contains("Instagram DM") ||
            reason.contains("작성 중") ||
            reason.contains("금융") ||
            reason.contains("뱅킹") ||
            reason.contains("결제") ||
            reason.contains("통화") ||
            reason.contains("ITV 내부")
    }

    private fun isPhoneDialerOrCallPackage(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        val lower = pkg.lowercase(java.util.Locale.ROOT)
        return lower.contains("incallui") ||
            lower.contains("dialer") ||
            lower.contains("telecom") ||
            lower.contains("phone.call")
    }

    /**
     * 남은 휴식 시간 HUD를 잠시 숨겨야 하는 개입 불가 상황(메신저·전화/VoIP·키보드 입력·금융·문서·잠금·ITV 내부 등)인지 판별합니다.
     * 개입 불가 상황에서는 HUD만 잠시 숨기고 휴식 미션 상태는 그대로 유지하여,
     * 해당 상황이 끝나면 남은 휴식 시간 HUD가 자동으로 다시 나타나도록 합니다.
     */
    private fun isUninterruptibleForRestHud(
        nowElapsed: Long,
        fgPkg: String?,
        observation: com.example.itv.domain.coaching.CoachingObservation
    ): Boolean {
        if (!unlocked() ||
            !Settings.canDrawOverlays(this) ||
            isNotificationOnlyActive() ||
            overlay != null ||
            completionView != null ||
            bedtimeCareController.isDialogShowing()
        ) return true

        if (isInActivePhoneOrVoipCall() || isPhoneDialerOrCallPackage(fgPkg)) return true
        if (WritingGuard.inAppForeground || fgPkg == packageName) return true
        if (observation.isActivelyWriting()) return true
        if (isAccessibilityProtectedReason(observation.guardReason)) return true

        if (WritingGuard.connected && (nowElapsed - WritingGuard.checkedAt) <= 3000L && WritingGuard.blocked) {
            if (isAccessibilityProtectedReason(WritingGuard.reason)) return true
        }

        if (JevSettings.isDocumentOrMessagingPackage(fgPkg)) return true
        if (com.example.itv.infrastructure.observation.GeneralAppTracker.isFinancialPackage(fgPkg)) return true

        val generalSnap = com.example.itv.infrastructure.observation.GeneralAppTracker.snapshot.value
        if (!fgPkg.isNullOrBlank() && generalSnap.packageName == fgPkg) {
            when (generalSnap.category) {
                com.example.itv.infrastructure.observation.InferredAppCategory.VOICE_CALL,
                com.example.itv.infrastructure.observation.InferredAppCategory.MESSENGER,
                com.example.itv.infrastructure.observation.InferredAppCategory.FINANCE,
                com.example.itv.infrastructure.observation.InferredAppCategory.DOCUMENT,
                com.example.itv.infrastructure.observation.InferredAppCategory.ITV_OWN -> return true
                else -> Unit
            }
        }
        return false
    }

    private fun syncPersistentRestMissionHud(
        nowElapsed: Long = SystemClock.elapsedRealtime(),
        fgPkg: String? = if (WritingGuard.inAppForeground) {
            packageName
        } else {
            JevObservationHub.foregroundPackage.takeIf { nowElapsed - JevObservationHub.checkedAt in 0..JevRuntime.FOREGROUND_FRESHNESS_MS }
        },
        observation: com.example.itv.domain.coaching.CoachingObservation = observer.snapshot()
    ) {
        val st = missionController.state
        val isIncompleteNonStrong = st.id != null &&
            st.started &&
            !st.pending &&
            st.offAt == null &&
            !(st.isStrong || st.requireFacedown)
        if (!persistentRestHudActive || !isIncompleteNonStrong) {
            if (persistentRestHudActive) {
                clearPersistentRestHudState()
            }
            return
        }

        val uninterruptible = isUninterruptibleForRestHud(nowElapsed, fgPkg, observation)
        if (uninterruptible) {
            if (overlayFactory.isMissionCountdownHudShowing()) {
                overlayFactory.dismissMissionCountdownHud()
                com.example.itv.composition.CoachingAccess.state(this, "개입 불가 상황 감지 · 남은 휴식 HUD 일시 숨김")
            }
            persistentRestHudHiddenForContext = true
            return
        }

        val nowLandscape = isLandscapeNow()
        val needShow = !overlayFactory.isMissionCountdownHudShowing() ||
            persistentRestHudHiddenForContext ||
            persistentRestHudLandscape != nowLandscape
        if (needShow) {
            val remainingSec = ((st.remainingRestMs + 999L) / 1000L).coerceAtLeast(1L)
            val rec = persistentRestHudRec ?: currentRecommendation ?: run {
                val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
                val ambient = tracker.snapshot.value
                com.example.itv.domain.coaching.RestMissionCatalog.pick(
                    ambient.posture,
                    false,
                    buildMissionSelectionContext(ambient, ambient.posture)
                ).also { persistentRestHudRec = it }
            }
            val targetDisplay = com.example.itv.domain.coaching.RestTimeDisplayPolicy.buildTargetDisplay(
                restSeconds = remainingSec,
                prepareSeconds = 0L
            )

            overlayFactory.showMissionCountdownHud(
                rec = rec,
                targetTimeStr = targetDisplay.approxEndTimeText,
                restDisplayDesc = targetDisplay.durationText,
                prepareSeconds = 0L,
                isResume = true,
                remainingRestSeconds = remainingSec
            )
            if (persistentRestHudHiddenForContext) {
                com.example.itv.composition.CoachingAccess.state(this, "개입 불가 상황 종료 · 남은 휴식 HUD 다시 표시")
            }
            persistentRestHudHiddenForContext = false
            persistentRestHudLandscape = nowLandscape
        }
    }

    private fun missionScreenOn() {
        // 화면이 실제로 꺼져서 휴식 측정이 시작된 상태(offAt != null)가 아니면 절대 facedown 감지를 중지하지 않음
        if (missionController.state.id == null || missionController.state.offAt == null || missionController.state.pending) return
        val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
        val needFacedown = missionController.state.requireFacedown || currentRecommendation?.isFacedownRequired == true
        val facedownObserved = if (needFacedown) {
            tracker.stopFacedownMonitoring()
        } else true
        val wake = missionController.screenOn(SystemClock.elapsedRealtime(), isFacedownObserved = facedownObserved)
        if (wake == com.example.itv.domain.coaching.TestMissionWake.INCOMPLETE) {
            val remainingMs = missionController.state.remainingRestMs
            val remainingSec = (remainingMs + 999L) / 1000L
            val isStrong = missionController.state.isStrong || missionController.state.requireFacedown
            val rec = currentRecommendation ?: run {
                val ambient = tracker.snapshot.value
                val posture = ambient.posture
                com.example.itv.domain.coaching.RestMissionCatalog.pick(posture, isStrong, buildMissionSelectionContext(ambient, posture))
            }
            val prepareSeconds = 10L

            if (isStrong) {
                // [강한 개입 전용]: 휴식을 다 채우지 않고 다시 킨 경우 카운트다운 없이 어두운 배경 + 남은 휴식 안내 창 + 캐릭터를 다시 띄워 휴식을 완료하도록 유도
                clearPersistentRestHudState()
                if (!unlocked()) {
                    // 잠금 화면 상태에서는 오버레이를 바로 붙이지 않고 잠금 해제 즉시 강한 개입 재시도 창을 표시합니다.
                    retryPending = true
                    isRestMissionFailure = true
                } else {
                    removeOverlay()
                    val (root, params) = overlayFactory.retryOffer(
                        onChoice = ::onChoice,
                        intensityOverride = CharacterIntensity.STRONG,
                        recommendation = rec,
                        remainingRestSeconds = remainingSec,
                        prepareSeconds = prepareSeconds
                    )
                    try {
                        wm.addView(root, params)
                        overlay = root
                        retryVisible = true
                        isRestMissionFailure = true
                        retryPending = false
                        overlayFactory.attachControls(
                            root = root,
                            onInteraction = { isInteracting ->
                                onPuppyInteractionStateChanged(isInteracting)
                            }
                        )
                    } catch (_: Exception) {
                        retryPending = true
                        isRestMissionFailure = true
                    }

                    tracker.onFacedownDetectedWhileScreenOn = {
                        com.example.itv.infrastructure.observation.accessibility.WritingGuardService.lockScreen()
                    }
                    tracker.startFacedownMonitoring()
                }
            } else {
                // [약한/보통 개입]: 남은 휴식 시간을 실제로 채울 때까지 미션과 상단 남은 휴식 HUD를 유지합니다.
                // 메신저·전화 등 개입 불가 상황에서는 syncPersistentRestMissionHud()가 HUD만 잠시 숨겼다가
                // 개입 불가 상황이 끝나면 자동으로 다시 표시합니다.
                handler.removeCallbacks(missionResumeTimeout)
                persistentRestHudActive = true
                persistentRestHudHiddenForContext = false
                persistentRestHudRec = rec
                persistentRestHudLandscape = null
                restHudWatchActive = true
                syncPersistentRestMissionHud()
            }
        } else if (wake == com.example.itv.domain.coaching.TestMissionWake.SUCCESS) {
            val rewardEligible = missionController.state.rewardEligible
            val completedRestSeconds = maxOf(
                missionController.state.accumulatedRestMs,
                missionController.state.requiredRestMs
            ) / 1000L
            handler.removeCallbacks(missionResumeTimeout)
            clearPersistentRestHudState()
            onMissionRestSuccess()
            if (rewardEligible) {
                // 수락된 휴식 미션 완료 시에만 산책 횟수와 휴식 시간을 누적하고, 새 코스 해금 회차에 엽서를 배달합니다 (Firestore 호출 0회)
                val appCtx = applicationContext
                jevUiScope.launch(Dispatchers.IO) {
                    runCatching {
                        com.example.itv.infrastructure.coaching.WalkPostcardStore
                            .recordCompletedRestAndDeliverPostcard(
                                context = appCtx,
                                restDurationSeconds = completedRestSeconds,
                            )
                    }
                }
            } else {
                // 미션을 수락하지 않고 강한 개입 중 화면을 꺼서 자동 휴식한 경우 보상 및 산책 카운트를 지급하지 않습니다.
                missionController.completionDisplayed()
                currentRecommendation = null
                activeMissionIntensity = null
                com.example.itv.composition.CoachingAccess.state(
                    this,
                    "강한 개입 자동 휴식 완료 · 미션 미수락으로 보상 미지급"
                )
            }
        }
    }
    private fun onMissionRestSuccess() {
        handler.removeCallbacks(missionResumeTimeout)
        clearPersistentRestHudState()
        retryPending = false
        isRestMissionFailure = false
        usageClock.clear()
        com.example.itv.infrastructure.observation.SessionCategoryTracker.clear()
        resetOfferState()
        resetPreInterventionSession()
        // currentRecommendation과 activeMissionIntensity는 checkMission()의 보상 오버레이/알림 표시 직후 정리
        lastOfferedIntensity = null
        landscapeDeferred = false
        escalationTracker.reset()
        if (jevMode()) {
            jev.onMissionRestSuccess()
        }
    }
    private fun checkMission() {
        if (!pm.isInteractive) {
            autoStartStrongMissionOnScreenOff()
            missionScreenOff()
        } else {
            missionScreenOn()
        }
        if (!missionController.state.pending || !unlocked() || completionView != null) return
        if (!missionController.state.rewardEligible) {
            missionController.completionDisplayed()
            currentRecommendation = null
            activeMissionIntensity = null
            return
        }
        if (!com.example.itv.composition.CoachingAccess.ready(this)) return
        if (missionController.state.id == null) return
        if (isNotificationOnlyActive() || !Settings.canDrawOverlays(this)) {
            val isStrongMission = missionController.state.isStrong
            val completedOption = missionController.state.selectedDurationOption
            val grant = com.example.itv.infrastructure.reward.UserRewardStore.grantMissionReward(
                context = this,
                isStrong = isStrongMission,
                durationOption = completedOption
            )
            missionController.completionDisplayed()
            currentRecommendation = null
            currentDurationOptions = emptyMap()
            activeMissionIntensity = null
            postMissionCompleteNotification(grant)
            return
        }
        val reason = WritingGuard.blockReason()
        if (reason != null && reason.contains("작성 중")) return
        val (box, params) = overlayFactory.completion(currentRecommendation, ::dismissCompletion)
        try {
            wm.addView(box, params); completionView = box
            // 오버레이 모드에서도 알림 전용 모드와 동일하게 완료 표시 시점에 보상을 즉시 확정하여
            // 탭 전에 오버레이가 닫히더라도 EXP·포인트가 유실되지 않도록 합니다.
            val isStrongMission = missionController.state.isStrong ||
                currentRecommendation?.isFacedownRequired == true
            val completedOption = missionController.state.selectedDurationOption
            val grant = com.example.itv.infrastructure.reward.UserRewardStore.grantMissionReward(
                context = this,
                isStrong = isStrongMission,
                durationOption = completedOption
            )
            overlayFactory.setCompletionReward(box, grant)
            missionController.completionDisplayed()
            overlayFactory.attachControls(box)
        } catch (_: Exception) {
            // Keep pending to retry when permission/window state permits it.
        }
    }
    private fun dismissCompletion() {
        completionView?.let { overlayFactory.removeControls(it); try { wm.removeView(it) } catch (_: Exception) {} }
        completionView = null
        if (!missionController.state.pending && missionController.state.id == null) {
            currentRecommendation = null
            currentDurationOptions = emptyMap()
            activeMissionIntensity = null
        }
    }
    private val handler = Handler(Looper.getMainLooper())
    private val usageClock: com.example.itv.domain.coaching.RestUsageClock get() = progress.usageClock
    private var waitingYoutube: Boolean
        get() = progress.waitingYoutube
        set(value) { progress.waitingYoutube = value }
    private var waitingTransition: Boolean
        get() = progress.waitingTransition
        set(value) { progress.waitingTransition = value }
    private val interventionMs = TestCoachingPolicy.INTERVENTION_MS
    private var overlay: View? = null
    private var displayedPackage: String? = null
    private var receiverRegistered = false
    private var running = false
    private var foregroundStarted = false
    private var nightGentleAlertFired = false
    private var nightBedtimeCarePending = false
    private val deferredImmersionBannerTracker = com.example.itv.domain.coaching.DeferredImmersionBannerTracker()
    private val bedtimeSnoozeTracker = com.example.itv.domain.sleep.BedtimeSnoozeTracker()
    private val passiveSleepTracker = com.example.itv.domain.sleep.PassiveSleepMonitorTracker()
    private var lastConsumedDirectGestureElapsedMs: Long = 0L
    private var lastGrayscaleExternalSyncElapsed = 0L
    private var wasLandscape = false
    private var landscapeDeferred = false
    private val portraitReturnRunnable = Runnable { onOrientationReturnedToPortrait() }
    private var safeSince: Long?
        get() = progress.safeSince
        set(value) { progress.safeSince = value }
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val pm by lazy { getSystemService(PowerManager::class.java) }
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    private fun unlocked() = observer.unlocked()
    private fun isLandscapeNow(config: Configuration = resources.configuration): Boolean {
        return when (config.orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> true
            Configuration.ORIENTATION_PORTRAIT -> false
            else -> try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val b = wm.currentWindowMetrics.bounds
                    b.width() > b.height()
                } else {
                    val dm = resources.displayMetrics
                    dm.widthPixels > dm.heightPixels
                }
            } catch (_: Exception) {
                false
            }
        }
    }
    private fun resetOfferState() {
        suppressedJevAllSessionId = null
        progress.reset()
        resetPreInterventionSession()
        deferredImmersionBannerTracker.resetAll()
        landscapeDeferred = false
    }
    private fun observeUsage(): Boolean {
        val isUnlocked = unlocked()
        val nowElapsed = SystemClock.elapsedRealtime()
        val ownAppFg = WritingGuard.inAppForeground
        val rawFgPkg = if (ownAppFg) packageName else JevObservationHub.foregroundPackage
        val fgPkg = if (ownAppFg) {
            packageName
        } else {
            rawFgPkg.takeIf { nowElapsed - JevObservationHub.checkedAt in 0..4000 }
        }
        val activePkg = fgPkg ?: rawFgPkg
        val isOwnApp = ownAppFg || (activePkg != null && (
            activePkg == packageName ||
            activePkg.startsWith("com.team.itv") ||
            activePkg.startsWith("com.example.itv")
        ))
        val isNonCountedSystem = fgPkg != null && (
            JevSettings.isLauncherPackage(fgPkg) ||
            JevSettings.isExcludedSystemPackage(fgPkg)
        )
        // 3단계 가중치 적용:
        // - 1:1 (FULL_1_TO_1): YouTube 쇼츠, Instagram 릴스 등 확정 숏폼
        // - 1:2 (MID_1_TO_2): 피드·SNS (인스타 피드/탐색, 유튜브 홈/피드, 커뮤니티/SNS) 및 게임
        // - 1:3 (LOW_1_TO_3): 유튜브 롱폼 영상, 인스타 DM, 웹/검색, 문서/메신저, 기타 일반 앱
        val weightTier = if (isUnlocked && !isOwnApp && !isNonCountedSystem) {
            com.example.itv.infrastructure.observation.UsageWeightResolver.resolveTier(fgPkg)
        } else {
            com.example.itv.domain.coaching.UsageWeightTier.LOW_1_TO_3
        }
        val isShortform = weightTier == com.example.itv.domain.coaching.UsageWeightTier.FULL_1_TO_1
        // 우리 앱(ITV)이나 홈 런처·시스템 UI 체류 중에는 사용 시간 증가를 일시정지하고 기존 누적값을 보존한다.
        val paused = isUnlocked && (isOwnApp || isNonCountedSystem)
        com.example.itv.infrastructure.observation.SessionCategoryTracker.observe(
            nowElapsed = nowElapsed,
            isUnlocked = isUnlocked,
            fgPkg = activePkg,
            paused = paused
        )
        com.example.itv.infrastructure.social.FriendActivityPresenceCoordinator.observeForeground(
            context = this,
            scope = jevUiScope,
            isUnlocked = isUnlocked,
            foregroundPkg = activePkg,
            isOwnApp = isOwnApp,
            isBedtimeCareActive = bedtimeCareController.isDialogShowing() ||
                com.example.itv.infrastructure.sleep.GrayscaleOverlayController.getInstance(this).isActive(),
            nowElapsedMs = nowElapsed,
            nowWallMs = System.currentTimeMillis()
        )
        return progress.observe(
            now = nowElapsed,
            using = isUnlocked,
            offerVisible = overlay != null,
            isShortform = isShortform,
            paused = paused,
            weightTier = weightTier,
            requiredRestMs = TestCoachingPolicy.naturalRestMs(jevMode())
        )
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // SCREEN_OFF is definitive even if PowerManager has not updated yet.
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                if (screenOffSinceWallMs == null) {
                    screenOffSinceWallMs = nowWall
                }
                dismissPassiveSleepPromptIfShowing()
                if (bedtimeCareController.hasCurrentDialog()) {
                    bedtimeCareController.dismissCurrentDialog()
                    if (notificationOfferIsBedtimeCare) {
                        clearNotificationOffer()
                    }
                    if (overlay == null && (responseController.offerId != null || responseController.offered)) {
                        if (JevFeature.available() && jev.hasActiveOffer()) {
                            jev.cancelled("화면 꺼짐 · 취침 케어 종료")
                        }
                        finishOffer("화면 꺼짐 · 취침 케어 창 정리")
                        responseController.offered = false
                        nightBedtimeCarePending = false
                        InterventionJournal.add(
                            this@CoachingMonitorService,
                            "bedtime-care",
                            "화면 꺼짐 감지 · 취침 케어 모달 자동 정리"
                        )
                    }
                }
                syncLatestDirectGestureToPassiveTracker()
                val passiveEpisode = passiveSleepTracker.onScreenOff(nowElapsed, nowWall, testMode())
                if (passiveEpisode != null) {
                    com.example.itv.infrastructure.sleep.PassiveSleepEpisodeStore.recordEpisode(
                        context = this@CoachingMonitorService,
                        episode = passiveEpisode,
                        nowWallMs = nowWall
                    )
                    InterventionJournal.add(
                        this@CoachingMonitorService,
                        "passive-sleep",
                        "야간 무조작 수면 구간 기록 (추정 입면 보정 준비)"
                    )
                }
                autoStartStrongMissionOnScreenOff()
                missionScreenOff()
                com.example.itv.infrastructure.social.FriendActivityPresenceCoordinator.onScreenOff(
                    context = this@CoachingMonitorService,
                    scope = jevUiScope,
                    nowWallMs = nowWall
                )
                if (overlay != null) {
                    removeOverlay()
                }
                progress.observe(
                    now = nowElapsed,
                    using = false,
                    offerVisible = overlay != null,
                    isShortform = false,
                    requiredRestMs = TestCoachingPolicy.naturalRestMs(jevMode())
                )
            } else {
                if (intent.action == Intent.ACTION_SCREEN_ON) {
                    lastUnlockedElapsed = SystemClock.elapsedRealtime()
                    missionScreenOn()
                    val wokeFromSleep = applyWallClockScreenOffRestIfNeeded()
                    // For devices without a lock screen (no ACTION_USER_PRESENT), run morning housekeeping once unlocked.
                    if (unlocked()) {
                        onUnlockedMorningHousekeeping(wokeFromSleep)
                    }
                } else if (intent.action == Intent.ACTION_USER_PRESENT) {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val nowWall = System.currentTimeMillis()
                    lastUnlockedElapsed = nowElapsed
                    passiveSleepTracker.onUserInteraction(nowElapsed, nowWall, testMode())
                    lastConsumedDirectGestureElapsedMs = nowElapsed
                    missionScreenOn()
                    val wokeFromSleep = applyWallClockScreenOffRestIfNeeded()
                    onUnlockedMorningHousekeeping(wokeFromSleep)
                }
                observeUsage()
                checkMission()
                syncPersistentRestMissionHud()
                checkRetry(transition = true)
                tryShowPendingFriendKnock()
            }
        }
    }

    /**
     * Runs O(1) morning wake-up housekeeping on actual unlock:
     * 1. Auto-restores ITV-owned bedtime screen filter (grayscale / warm blue-light) after sleep or morning wakeup.
     * 2. Shows pending cognitive-offloading morning briefing only once enough sleep/morning time has elapsed.
     */
    private fun onUnlockedMorningHousekeeping(wokeFromSleep: Boolean) {
        val nowWall = System.currentTimeMillis()
        if (wokeFromSleep) {
            if (bedtimeCareController.autoRestoreScreenFilterAfterSleep()) {
                InterventionJournal.add(this, "bedtime-filter", "수면 후 기상 감지 · 화면 색상 자동 복원")
            }
        } else if (bedtimeCareController.autoRestoreStaleScreenFilterIfNeeded(nowWall)) {
            InterventionJournal.add(this, "bedtime-filter", "아침 기상 감지 · 야간 화면 색상 자동 복원")
        }

        val pendingMemo = com.example.itv.infrastructure.sleep.BedtimeMemoStore.getInstance(this).getPendingMemo()
        if (pendingMemo != null) {
            val lastSleep = com.example.itv.infrastructure.sleep.SleepWakeCycleStore.getLastCompletedSleep(this)
            val sleptSinceMemo = wokeFromSleep || (
                lastSleep != null &&
                    lastSleep.sleepEndWallMs > pendingMemo.savedAt &&
                    lastSleep.durationMs >= com.example.itv.domain.sleep.SleepWakeCyclePolicy.MIN_SLEEP_CYCLE_MS
                )
            bedtimeCareController.showMorningBriefingIfNeeded(
                currentPkg = JevObservationHub.foregroundPackage,
                nowWallMs = nowWall,
                hasCompletedSleepSinceMemo = sleptSinceMemo
            )
        }
    }

    /**
     * Doze/화면 꺼짐 중 1초 핸들러가 지연되더라도 실제 경과 시간(wall-clock) 기준으로
     * 자발적 휴식(Jev 3분 / 테스트 15초)이 충족되었으면 사용량·암실 누적·사전 개입 상태를 깔끔히 초기화합니다.
     * @return true if a plausible completed sleep wake-up (>= 3h) was recognized on this unlock.
     */
    private fun applyWallClockScreenOffRestIfNeeded(): Boolean {
        val offAt = screenOffSinceWallMs ?: return false
        // 미완료 휴식 미션(특히 엎어두기 필수 강한 개입)이 남아있는 경우 자연 휴식으로 상태를 초기화하지 않습니다.
        if (missionController.state.id != null && !missionController.state.pending) {
            if (unlocked()) {
                screenOffSinceWallMs = null
            }
            return false
        }
        val nowWall = System.currentTimeMillis()
        val isUnlockedNow = unlocked()
        val recentEpisodes = com.example.itv.infrastructure.sleep.PassiveSleepEpisodeStore
            .getRecentEpisodes(this, nowWall)
        val effectiveSleepStart = com.example.itv.domain.sleep.PassiveSleepBacktracker
            .backtrackSingleScreenOff(offAt, nowWall, recentEpisodes)
        var wokeFromPlausibleSleep = false
        if (isUnlockedNow && (nowWall - effectiveSleepStart) >= com.example.itv.domain.sleep.SleepWakeCyclePolicy.MIN_SLEEP_CYCLE_MS) {
            // 3시간 이상 수면(야간 무조작 역추적 포함) 후 잠금 해제 -> 이른 밤 용무 비사용이 아닌 경우에만 기상 완료 처리
            val source = if (effectiveSleepStart < offAt) "SERVICE_PASSIVE_BACKTRACK" else "SERVICE_SCREEN_OFF"
            wokeFromPlausibleSleep = com.example.itv.infrastructure.observation.LightAndBrightnessTracker
                .getInstance(this)
                .onWakeUpFromSleep(effectiveSleepStart, nowWall, source = source)
        }
        val naturalRestMs = TestCoachingPolicy.naturalRestMs(jevMode())
        if (nowWall - offAt >= naturalRestMs) {
            usageClock.clear()
            com.example.itv.infrastructure.observation.SessionCategoryTracker.clear()
            resetOfferState()
            escalationTracker.reset()
            nightGentleAlertFired = false
            nightBedtimeCarePending = false
            deferredImmersionBannerTracker.resetAll()
            bedtimeSnoozeTracker.reset()
            if (com.example.itv.presentation.coaching.LongformDiagnosticHud.isShowing) {
                com.example.itv.presentation.coaching.LongformDiagnosticHud.setSleepingState(false)
            }
            if (com.example.itv.presentation.coaching.MiniMungOverlay.isShowing) {
                com.example.itv.presentation.coaching.MiniMungOverlay.setSleepingState(false)
            }
            if (jevMode()) {
                jev.resetProbability("SCREEN_OFF_NATURAL_REST")
            }
        }
        if (isUnlockedNow) {
            screenOffSinceWallMs = null
        }
        return wokeFromPlausibleSleep
    }

    @Volatile private var ownAppIdleSettled: Boolean = false
    @Volatile private var lastOwnAppIdleJevCheckElapsed: Long = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            if (!CoachingAutoStart.enabled(this@CoachingMonitorService) || !com.example.itv.composition.CoachingAccess.ready(this@CoachingMonitorService)) {
                com.example.itv.composition.CoachingAccess.state(this@CoachingMonitorService, "동의 또는 권한이 해제되어 중지됨")
                running = false; stopSelf(); return
            }
            val nowElapsed = SystemClock.elapsedRealtime()
            val ownAppIdleNow = WritingGuard.inAppForeground &&
                overlay == null &&
                completionView == null &&
                missionController.state.id == null &&
                !reactionInProgress &&
                !retryPending &&
                !retryVisible &&
                !notificationChoiceSheetOpen &&
                !bedtimeCareController.isDialogShowing()
            // Fast-path while user is browsing normal ITV tabs (Home/Sleep/Character/Settings):
            // Once the initial entry tick has paused usageClock/Jev and updated diagnostics, stay
            // completely quiet on the main thread (no Binder IPCs, no JevState allocations, no
            // WeeklyMailbox checks) and wake immediately via notifyOwnAppExited() or screen events.
            if (ownAppIdleNow && ownAppIdleSettled && !diagnosticsUiActive && !LongformDiagnosticHud.isExpanded && !MiniMungOverlay.isExpanded) {
                val isUnlockedNow = unlocked()
                if (!isUnlockedNow) {
                    ownAppIdleSettled = false
                } else {
                    if (jevMode() && nowElapsed - lastOwnAppIdleJevCheckElapsed >= 30_000L) {
                        lastOwnAppIdleJevCheckElapsed = nowElapsed
                        jev.tick(unlocked = true, missionActive = false, offerVisible = false)
                    }
                    if (running) handler.postDelayed(this, 10_000L)
                    return
                }
            }

            val currentJevMode = jevMode()
            if (lastJevMode != null && lastJevMode != currentJevMode) {
                if (overlay == null && missionController.state.id == null) {
                    usageClock.clear()
                    resetOfferState()
                }
            }
            lastJevMode = currentJevMode
            val nowLandscape = isLandscapeNow()
            if (wasLandscape && !nowLandscape) {
                handler.removeCallbacks(portraitReturnRunnable)
                handler.postDelayed(portraitReturnRunnable, 350L)
            } else if (!wasLandscape && nowLandscape) {
                handler.removeCallbacks(portraitReturnRunnable)
                onOrientationEnteredLandscape()
            }
            wasLandscape = nowLandscape
            if (!unlocked()) {
                if (screenOffSinceWallMs == null) {
                    screenOffSinceWallMs = System.currentTimeMillis()
                }
            } else {
                if (screenOffSinceWallMs != null) {
                    lastUnlockedElapsed = nowElapsed
                    missionScreenOn()
                    applyWallClockScreenOffRestIfNeeded()
                }
            }
            checkMission()
            val isStrong = overlayFactory.isStrong(overlay)
            val usageObserved = observeUsage()
            val using = if (currentJevMode) unlocked() else (if (isStrong) unlocked() else usageObserved)
            val observation = observer.snapshot()
            val fgPkg = if (WritingGuard.inAppForeground) {
                packageName
            } else {
                JevObservationHub.foregroundPackage.takeIf { nowElapsed - JevObservationHub.checkedAt in 0..JevRuntime.FOREGROUND_FRESHNESS_MS }
            }
            syncPersistentRestMissionHud(nowElapsed, fgPkg, observation)
            val leftDisplayedApp = !isRestMissionFailure && displayedPackage != null && fgPkg != null && fgPkg != displayedPackage && !JevObservationHub.isTransientSystemPackage(fgPkg)
            val isWriting = observation.isActivelyWriting()
            if (overlay != null) {
                if (isStrong) {
                    if (!unlocked()) handleStrongOverlayWhenLocked()
                } else if (reactionInProgress || puppyInteracting) {
                    // 쉬기 미션 카드·반응 애니메이션 표시 중 또는 사용자가 강아지를 터치·드래그 중에는
                    // 화면 꺼짐(잠금) 외의 조건으로 강제 종료하지 않음
                    if (!unlocked()) {
                        removeOverlay()
                    }
                } else {
                    if (!using || isWriting || leftDisplayedApp) {
                        val isAppSwitch = leftDisplayedApp && offerFromJev && !offerIsPreIntervention && !offerIsFriendKnock
                        if (currentJevMode && isAppSwitch) {
                            jev.transferOnAppSwitch()
                        }
                        removeOverlay(preserveForAppSwitch = currentJevMode && isAppSwitch)
                    }
                }
            }
            if (jevMode()) {
                jev.tick(
                    using,
                    missionController.state.id != null || completionView != null || reactionInProgress || retryPending || retryVisible || notificationChoiceSheetOpen,
                    overlay != null || notificationChoiceSheetOpen
                )
                val current = when {
                    reactionInProgress || puppyInteracting -> true
                    offerIsPreIntervention || offerIsFriendKnock -> true
                    retryVisible -> if (isRestMissionFailure) true else canContinueJevRetry()
                    else -> jev.canKeepDisplayed()
                }
                if (overlay != null) {
                    if (isStrong) {
                        if (!unlocked()) handleStrongOverlayWhenLocked()
                    } else if (reactionInProgress || puppyInteracting) {
                        if (!unlocked()) {
                            removeOverlay()
                        }
                    } else {
                        if (!using || isWriting || !current) {
                            val isAppSwitch = !current && leftDisplayedApp && offerFromJev && !offerIsPreIntervention && !offerIsFriendKnock
                            if (isAppSwitch) {
                                jev.transferOnAppSwitch()
                            }
                            removeOverlay(preserveForAppSwitch = isAppSwitch)
                        }
                    }
                }
                syncJevSessionSuppressionExpiry()
                if (overlay == null && !notificationChoiceSheetOpen && !responseController.suppressed && !bedtimeCareController.isDialogShowing() && jev.canShow(transition = false)) showPuppy(transition = false)
            } else if (!reactionInProgress && !puppyInteracting && !notificationChoiceSheetOpen) {
                if (!isStrong) {
                    progress.tick(nowElapsed, using, observation, overlay != null)
                }
            }
            val ownAppIdle = WritingGuard.inAppForeground &&
                overlay == null &&
                completionView == null &&
                missionController.state.id == null &&
                !reactionInProgress &&
                !retryPending &&
                !retryVisible &&
                !notificationChoiceSheetOpen &&
                !bedtimeCareController.isDialogShowing()
            if (!ownAppIdle) {
                ownAppIdleSettled = false
                tryShowPendingFriendKnock()
                updateDarkUsageAccumulation(nowElapsed, using, fgPkg)
                maybeShowContextualPreIntervention(nowElapsed, transition = false)
                checkNightContinuousBudget(nowElapsed)
                checkDeferredImmersionBanner(nowElapsed)
                checkBedtimeSnooze(nowElapsed, fromTransition = false)
                checkPassiveSleep(nowElapsed, using, isWriting)
                checkRetry()
                val overlayOrMissionActive = overlay != null ||
                    completionView != null ||
                    missionController.state.id != null ||
                    reactionInProgress ||
                    retryPending ||
                    retryVisible ||
                    bedtimeCareController.isDialogShowing()
                WeeklyMailboxNotificationCoordinator.onMonitorTick(
                    context = this@CoachingMonitorService,
                    scope = jevUiScope,
                    isCoachingOverlayOrMissionActive = overlayOrMissionActive,
                    isWritingActive = isWriting,
                    currentForegroundPkg = fgPkg,
                )
                AmbiguousSleepNotificationCoordinator.onMonitorTick(
                    context = this@CoachingMonitorService,
                    scope = jevUiScope,
                    isCoachingOverlayOrMissionActive = overlayOrMissionActive,
                    isWritingActive = isWriting,
                    currentForegroundPkg = fgPkg,
                )
            } else {
                lastDarkTickElapsed = null
                brightAmbientHoldMs = 0L
                ownAppIdleSettled = true
                lastOwnAppIdleJevCheckElapsed = nowElapsed
            }
            publishDiagnostics()
            val nextTickDelayMs = when {
                ownAppIdle && !diagnosticsUiActive && !LongformDiagnosticHud.isExpanded && !MiniMungOverlay.isExpanded -> 10_000L
                ownAppIdle -> 2500L
                else -> 1000L
            }
            if (running) handler.postDelayed(this, nextTickDelayMs)
        }
    }

    /**
     * 그림자 가드와 시간대·자세 기반 실질 암실 체류 시간을 누적·감쇠하고,
     * 자발적 휴식이 확인되면 세션 사전 개입 상태를 초기화합니다.
     */
    private fun updateDarkUsageAccumulation(now: Long, using: Boolean, fgPkg: String?) {
        val naturalRestMs = TestCoachingPolicy.naturalRestMs(jevMode())
        val currentUsedMs = if (jevMode()) {
            jev.sessionState("ALL")?.continuousMs ?: jev.state.value.context?.continuousMs ?: 0L
        } else {
            usageClock.usedMs
        }
        if (currentUsedMs == 0L || usageClock.restMs >= naturalRestMs) {
            resetPreInterventionSession()
            return
        }
        val isOwnOrSystem = fgPkg == null ||
            fgPkg == packageName ||
            fgPkg.startsWith("com.team.itv") ||
            fgPkg.startsWith("com.example.itv") ||
            JevSettings.isLauncherPackage(fgPkg) ||
            JevSettings.isExcludedSystemPackage(fgPkg)
        val darkStatus = com.example.itv.infrastructure.observation.LightAndBrightnessTracker
            .getInstance(this)
            .evaluateEffectiveDarkRoom(nowElapsedMs = now, isTestMode = testMode())
        val prev = lastDarkTickElapsed
        lastDarkTickElapsed = now
        if (prev == null) return

        val step = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.stepDarkAccumulation(
            currentDarkMs = darkUsageAccumulatedMs,
            currentBrightHoldMs = brightAmbientHoldMs,
            deltaMs = now - prev,
            isActivelyUsingTargetApp = using && !isOwnOrSystem,
            isEffectiveDark = darkStatus.isDark,
            ambientLux = darkStatus.lux,
            isOccluded = darkStatus.isOccluded
        )
        darkUsageAccumulatedMs = step.darkAccumulatedMs
        brightAmbientHoldMs = step.brightHoldMs
    }

    /**
     * 취침 전/경과 암실 또는 어두운 환경에서 일정 시간 사용 시
     * 본 개입(보통 개입 또는 취침 케어) 이전에 화면 구석의 약한 개입(GENTLE)을 사전 개입으로 자동 실행합니다.
     */
    private fun maybeShowContextualPreIntervention(now: Long, transition: Boolean): Boolean {
        if (!running || preInterventionTriggeredInSession) return false
        if (isInActivePhoneOrVoipCall()) return false
        if (!transition && lastUnlockedElapsed > 0L && (now - lastUnlockedElapsed) < 5000L) return false
        if (overlay != null || activeNotificationOfferId != null || notificationChoiceSheetOpen ||
            completionView != null ||
            missionController.state.id != null || bedtimeCareController.isDialogShowing()
        ) return false
        if (responseController.offered || responseController.suppressed) return false
        if (responseController.retryAt != null && now < (responseController.retryAt ?: 0L)) return false

        val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
        val ambient = tracker.snapshot.value
        val darkStatus = tracker.evaluateEffectiveDarkRoom(nowElapsedMs = now, isTestMode = testMode())
        val currentContinuousMs = if (jevMode()) {
            jev.sessionState("ALL")?.continuousMs ?: jev.state.value.context?.continuousMs ?: 0L
        } else {
            usageClock.usedMs
        }
        val resolvedBedtimeDistance = when {
            ambient.isBedtimeCareSkippedTonight -> null
            ambient.hasWokenUpFromSleep -> ambient.effectiveBedtimeDistanceMinutes
            else -> ambient.effectiveBedtimeDistanceMinutes ?: jev.state.value.context?.bedtimePassedMinutes
        }
        val decision = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.evaluate(
            ambientLux = darkStatus.lux,
            isOccluded = darkStatus.isOccluded,
            bedtimeDistanceMinutes = resolvedBedtimeDistance,
            isPastBedtime = !ambient.isBedtimeCareSkippedTonight &&
                !ambient.hasWokenUpFromSleep &&
                ambient.bedtimePhase == com.example.itv.infrastructure.observation.BedtimePhase.PAST_BEDTIME,
            isApproachingBedtime = !ambient.isBedtimeCareSkippedTonight &&
                !ambient.hasWokenUpFromSleep &&
                ambient.bedtimePhase == com.example.itv.infrastructure.observation.BedtimePhase.APPROACHING,
            continuousUsedMs = currentContinuousMs,
            darkAccumulatedMs = darkUsageAccumulatedMs,
            alreadyTriggeredInSession = preInterventionTriggeredInSession,
            isTestMode = testMode(),
            screenBrightness = ambient.screenBrightness,
            isLikelyShadow = darkStatus.isLikelyShadow,
            isLyingDown = darkStatus.isLyingDown,
            isEveningOrNight = darkStatus.isEveningOrNight,
            recommendedRangeMinutes = if (!ambient.isBedtimeCareSkippedTonight && ambient.isUsingRecommendedBedtime) {
                ambient.recommendedBedtimeRangeMinutes
            } else null,
            recommendedWindowLabel = if (!ambient.isBedtimeCareSkippedTonight && ambient.isUsingRecommendedBedtime) {
                ambient.recommendedBedtimeWindowLabel
            } else null,
            isIrregularBedtimePattern = ambient.isIrregularBedtimePattern
        ) ?: return false

        if (isLandscapeNow()) {
            landscapeDeferred = true
            return false
        }

        return showGentlePreIntervention(decision, transition = transition)
    }

    private fun showGentlePreIntervention(
        decision: com.example.itv.domain.coaching.PreInterventionDecision,
        transition: Boolean
    ): Boolean {
        if (overlay != null || activeNotificationOfferId != null || notificationChoiceSheetOpen ||
            completionView != null ||
            missionController.state.id != null || bedtimeCareController.isDialogShowing()
        ) return false
        if (isInActivePhoneOrVoipCall()) return false
        val notificationOnly = isNotificationOnlyActive()
        if (!unlocked() || !com.example.itv.composition.CoachingAccess.ready(this)) return false
        if (!notificationOnly && !Settings.canDrawOverlays(this)) return false

        if (WritingGuard.blockReason() != null || observer.snapshot().isActivelyWriting()) return false
        val currentFg = JevObservationHub.foregroundPackage
        if (currentFg == null ||
            currentFg == packageName ||
            currentFg.startsWith("com.team.itv") ||
            currentFg.startsWith("com.example.itv") ||
            JevSettings.isLauncherPackage(currentFg) ||
            JevSettings.isExcludedSystemPackage(currentFg) ||
            JevSettings.isDocumentOrMessagingPackage(currentFg) ||
            com.example.itv.infrastructure.observation.GeneralAppTracker.isFinancialPackage(currentFg)
        ) return false

        val ytMode = com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.snapshot.value.mode
        if (currentFg == JevSettings.YOUTUBE && ytMode == com.example.itv.infrastructure.observation.youtube.YoutubeWatchMode.SHORTS_COMMENTS) {
            return false
        }
        val igMode = com.example.itv.infrastructure.observation.instagram.InstagramTracker.snapshot.value.mode
        if (currentFg == JevSettings.INSTAGRAM && (
                igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.COMMENTS ||
                    igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.STORY ||
                    igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.DM
                )
        ) {
            return false
        }
        if (currentFg != JevSettings.YOUTUBE &&
            currentFg != JevSettings.INSTAGRAM &&
            com.example.itv.infrastructure.observation.GeneralAppTracker.isInterventionDeferredOrBlocked(currentFg)
        ) {
            return false
        }
        if (!transition) {
            val isWatchingShortform = YoutubeProbe.screenState() == 1 ||
                ReelsProbe.screenState() == 1 ||
                com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyInShortsOrComments() ||
                com.example.itv.infrastructure.observation.instagram.InstagramTracker.isActivelyInReelsCommentsOrStory()
            val isWatchingLongform = com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyWatchingLongform()
            if (isWatchingShortform || isWatchingLongform) return false
        }

        val ambient = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).snapshot.value
        val showLateWake = shouldShowLateWakeOption(ambient)
        val rec = prepareDurationOptions(ambient, ambient.posture, isStrong = false)
        lastOfferedIntensity = CharacterIntensity.GENTLE
        if (notificationOnly) {
            val now = SystemClock.elapsedRealtime()
            val preId = "pre-" + java.util.UUID.randomUUID().toString().take(4)
            val coachingSettings = com.example.itv.infrastructure.coaching.UserCoachingSettingsStore.getInstance(this).loadSettings()
            offerFromJev = false
            offerIsPreIntervention = true
            preInterventionTriggeredInSession = true
            preInterventionShownAtElapsed = now
            landscapeDeferred = false
            displayedPackage = currentFg
            responseController.offered = true
            responseController.offerId = preId
            responseController.deadline = now + 45_000L
            InterventionJournal.add(this, preId, "사전 개입 알림 전송 (알림만 받기 · ${decision.kind.label})")
            postNotificationCoachingOffer(
                offerId = preId,
                reasons = listOf(decision.reason),
                recommendation = rec,
                tone = coachingSettings.tone,
                intensity = CharacterIntensity.GENTLE,
                isPreIntervention = true,
                showLateWakeOption = showLateWake,
                customBodyOverride = decision.bubbleContent.toPlainText(),
                requiredRestSeconds = selectedDurationOption.durationSeconds(testMode()),
                defaultDurationOption = selectedDurationOption,
                durationRecommendations = currentDurationOptions,
                useTestModeDurations = testMode(),
            )
            handler.removeCallbacks(offerTimeout)
            handler.postDelayed(offerTimeout, 45_000L)
            com.example.itv.composition.CoachingAccess.state(this, "사전 개입 알림 전송 · ${decision.kind.label}")
            return true
        }
        val (root, params) = overlayFactory.offer(
            ::onChoice,
            listOf(decision.reason),
            intensityOverride = CharacterIntensity.GENTLE,
            recommendation = rec,
            bubbleOverride = decision.bubbleContent,
            showLateWakeOption = showLateWake
        )
        return try {
            val now = SystemClock.elapsedRealtime()
            wm.addView(root, params)
            overlay = root
            offerFromJev = false
            offerIsPreIntervention = true
            preInterventionTriggeredInSession = true
            preInterventionShownAtElapsed = now
            landscapeDeferred = false
            displayedPackage = currentFg
            responseController.offered = true
            responseController.offerId = "pre-" + java.util.UUID.randomUUID().toString().take(4)
            InterventionJournal.add(this, responseController.offerId!!, "사전 개입 표시 (약하게 · ${decision.kind.label})")
            overlayFactory.attachControls(root = root)
            com.example.itv.composition.CoachingAccess.state(this, "사전 개입(약하게) 표시 · ${decision.kind.label}")
            true
        } catch (_: Exception) {
            offerIsPreIntervention = false
            removeOverlay()
            false
        }
    }

    /**
     * 친구 '똑똑' 수신 리스너를 로그인 상태·확정 친구 유무·설정(`isKnockReceiveEnabled`)에 맞게 연결/해제합니다.
     * 친구가 0명인 사용자는 백그라운드 Firestore 리스너를 열지 않아 불필요한 읽기/네트워크를 0으로 유지합니다.
     */
    private fun syncFriendKnockListener() {
        val receiveEnabled = com.example.itv.infrastructure.social.FriendActivitySharePrefs.isKnockReceiveEnabled(this)
        val fbUser = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser }.getOrNull()
        val socialUid = fbUser?.takeIf { !it.isAnonymous && it.uid.isNotBlank() }?.uid
        val hasFriends = socialUid != null &&
            com.example.itv.infrastructure.social.FriendActivitySharePrefs.hasConfirmedFriends(this, socialUid)

        if (!receiveEnabled || socialUid == null || !hasFriends) {
            friendKnockListener?.remove()
            friendKnockListener = null
            friendKnockListenerUid = null
            pendingFriendKnock = null
            return
        }

        if (friendKnockListener != null && friendKnockListenerUid == socialUid) {
            return
        }

        friendKnockListener?.remove()
        friendKnockListener = null
        friendKnockListenerUid = socialUid
        friendKnockListener = com.example.itv.infrastructure.social.FriendStreakRepository.observeIncomingFriendKnocks { knock ->
            handler.post { onIncomingFriendKnock(knock) }
        }
    }

    private fun onIncomingFriendKnock(knock: com.example.itv.domain.social.FriendKnockRecord) {
        if (!com.example.itv.infrastructure.social.FriendActivitySharePrefs.isKnockReceiveEnabled(this)) return
        val key = "${knock.id}@${knock.createdAt}"
        if (key in handledFriendKnockKeys) return
        val nowMs = System.currentTimeMillis()
        if (!com.example.itv.domain.social.FriendStreakPolicy.isIncomingKnockValid(knock, nowMs)) {
            com.example.itv.infrastructure.social.FriendStreakRepository.markFriendKnockConsumedAsync(knock.id, knock.createdAt)
            return
        }
        val current = pendingFriendKnock
        if (current == null || knock.createdAt >= current.createdAt) {
            pendingFriendKnock = knock
        }
        tryShowPendingFriendKnock()
    }

    private fun triggerLocalTestFriendKnock(senderName: String) {
        val nowMs = System.currentTimeMillis()
        val fakeKnock = com.example.itv.domain.social.FriendKnockRecord(
            id = "local_test_knock",
            fromUid = "preview_sender",
            toUid = "preview_me",
            fromName = senderName.trim().ifBlank { "지은" },
            message = com.example.itv.domain.social.FriendStreakPolicy.buildFriendlyKnockMessage(senderName, nowMs),
            createdAt = nowMs,
            expiresAtMs = nowMs + com.example.itv.domain.social.FriendStreakPolicy.FRIEND_KNOCK_TTL_MS,
            consumed = false
        )
        val shown = showFriendKnockPreIntervention(fakeKnock, isLocalTest = true)
        if (!shown) {
            android.widget.Toast.makeText(
                this,
                "오버레이·알림 권한을 확인하거나 열린 팝업을 닫은 뒤 다시 눌러 주세요",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun tryShowPendingFriendKnock(): Boolean {
        val knock = pendingFriendKnock ?: return false
        if (!com.example.itv.infrastructure.social.FriendActivitySharePrefs.isKnockReceiveEnabled(this)) {
            pendingFriendKnock = null
            return false
        }
        val nowMs = System.currentTimeMillis()
        if (!com.example.itv.domain.social.FriendStreakPolicy.isIncomingKnockValid(knock, nowMs)) {
            pendingFriendKnock = null
            com.example.itv.infrastructure.social.FriendStreakRepository.markFriendKnockConsumedAsync(knock.id, knock.createdAt)
            return false
        }
        if (showFriendKnockPreIntervention(knock, isLocalTest = false)) {
            pendingFriendKnock = null
            return true
        }
        return false
    }

    /**
     * 친구가 보낸 '똑똑'을 대기 상태(연속 사용 임계치·숏폼/롱폼 전환 대기 등) 없이
     * 개입 불가능 상태가 아니라면 즉시 부드러운 사전 개입(GENTLE)으로 표시합니다.
     *
     * 일반 사전 개입(`preInterventionTriggeredInSession`) 및 저항 격상(`escalationTracker`)과
     * 100% 독립적으로 동작합니다.
     */
    private fun showFriendKnockPreIntervention(
        knock: com.example.itv.domain.social.FriendKnockRecord,
        isLocalTest: Boolean
    ): Boolean {
        if (overlay != null || activeNotificationOfferId != null || completionView != null ||
            missionController.state.id != null || bedtimeCareController.isDialogShowing() ||
            reactionInProgress || retryVisible
        ) return false

        val notificationOnly = isNotificationOnlyActive()
        if (!unlocked()) return false
        if (!isLocalTest && !com.example.itv.composition.CoachingAccess.ready(this)) return false
        if (!notificationOnly && !Settings.canDrawOverlays(this)) return false
        if (notificationOnly && !com.example.itv.composition.CoachingAccess.notifications(this)) return false

        // 개입 불가능 상태만 차단 (대기 상태/연속 사용 임계치/전환 대기는 적용하지 않음)
        if (!isLocalTest) {
            if (isInActivePhoneOrVoipCall()) return false
            if (isLandscapeNow()) return false
            if (WritingGuard.blockReason() != null || observer.snapshot().isActivelyWriting()) return false

            val currentFg = JevObservationHub.foregroundPackage
            if (currentFg == null ||
                currentFg == packageName ||
                currentFg.startsWith("com.team.itv") ||
                currentFg.startsWith("com.example.itv") ||
                JevSettings.isLauncherPackage(currentFg) ||
                JevSettings.isExcludedSystemPackage(currentFg) ||
                JevSettings.isDocumentOrMessagingPackage(currentFg) ||
                com.example.itv.infrastructure.observation.GeneralAppTracker.isFinancialPackage(currentFg)
            ) return false

            val ytMode = com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.snapshot.value.mode
            if (currentFg == JevSettings.YOUTUBE && ytMode == com.example.itv.infrastructure.observation.youtube.YoutubeWatchMode.SHORTS_COMMENTS) {
                return false
            }
            val igMode = com.example.itv.infrastructure.observation.instagram.InstagramTracker.snapshot.value.mode
            if (currentFg == JevSettings.INSTAGRAM && (
                    igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.COMMENTS ||
                        igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.STORY ||
                        igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.DM
                    )
            ) {
                return false
            }
            if (currentFg != JevSettings.YOUTUBE &&
                currentFg != JevSettings.INSTAGRAM &&
                com.example.itv.infrastructure.observation.GeneralAppTracker.isInterventionDeferredOrBlocked(currentFg)
            ) {
                return false
            }
        }

        val currentFg = JevObservationHub.foregroundPackage ?: packageName
        val ambient = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).snapshot.value
        val missionContext = buildMissionSelectionContext(ambient, ambient.posture)
        val rec = com.example.itv.domain.coaching.RestMissionCatalog.pick(ambient.posture, false, missionContext)
        currentRecommendation = rec

        val bubble = com.example.itv.domain.social.FriendStreakPolicy.buildFriendKnockBubbleContent(
            senderName = knock.fromName,
            seed = knock.createdAt
        )
        val knockOfferId = (if (isLocalTest) "knock-test-" else "knock-") + java.util.UUID.randomUUID().toString().take(4)

        if (!isLocalTest) {
            val dedupeKey = "${knock.id}@${knock.createdAt}"
            if (handledFriendKnockKeys.size >= 32) {
                handledFriendKnockKeys.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
            }
            handledFriendKnockKeys.add(dedupeKey)
            com.example.itv.infrastructure.social.FriendStreakRepository.markFriendKnockConsumedAsync(
                knockId = knock.id,
                createdAt = knock.createdAt
            )
        }

        if (notificationOnly) {
            val now = SystemClock.elapsedRealtime()
            val coachingSettings = com.example.itv.infrastructure.coaching.UserCoachingSettingsStore.getInstance(this).loadSettings()
            offerFromJev = false
            offerIsPreIntervention = false
            offerIsFriendKnock = true
            activeFriendKnockSenderName = knock.fromName
            landscapeDeferred = false
            displayedPackage = if (isLocalTest) null else currentFg
            responseController.offered = true
            responseController.offerId = knockOfferId
            responseController.deadline = now + 45_000L
            InterventionJournal.add(this, knockOfferId, "친구 똑똑 알림 표시 (${knock.fromName}님 · 일반 개입/격상과 별개)")
            postNotificationCoachingOffer(
                offerId = knockOfferId,
                reasons = listOf("${knock.fromName}님이 보낸 똑똑"),
                recommendation = rec,
                tone = coachingSettings.tone,
                intensity = CharacterIntensity.GENTLE,
                isPreIntervention = true,
                customBodyOverride = bubble.toPlainText(),
                requiredRestSeconds = TestCoachingPolicy.calculateRestMs(false, usageClock.usedMs) / 1000L,
            )
            handler.removeCallbacks(offerTimeout)
            handler.postDelayed(offerTimeout, 45_000L)
            com.example.itv.composition.CoachingAccess.state(this, "${knock.fromName}님 똑똑 알림 표시")
            return true
        }

        val (root, params) = overlayFactory.offer(
            ::onChoice,
            listOf("${knock.fromName}님이 보낸 똑똑"),
            intensityOverride = CharacterIntensity.GENTLE,
            recommendation = rec,
            bubbleOverride = bubble
        )
        return try {
            wm.addView(root, params)
            overlay = root
            offerFromJev = false
            offerIsPreIntervention = false
            offerIsFriendKnock = true
            activeFriendKnockSenderName = knock.fromName
            landscapeDeferred = false
            displayedPackage = if (isLocalTest) null else currentFg
            responseController.offered = true
            responseController.offerId = knockOfferId
            InterventionJournal.add(this, knockOfferId, "친구 똑똑 사전 개입 표시 (${knock.fromName}님 · 일반 개입/격상과 별개)")
            overlayFactory.attachControls(root = root)
            com.example.itv.composition.CoachingAccess.state(this, "${knock.fromName}님의 똑똑 표시")
            true
        } catch (_: Exception) {
            offerIsFriendKnock = false
            activeFriendKnockSenderName = null
            removeOverlay()
            false
        }
    }

    /**
     * 야간 취침 후보 시간대(암실/야간)에서 연속 사용 예산(정규 30분, 테스트 30초) 초과 여부를 감시합니다.
     * 게임이나 롱폼 시청 중이라면 큰 팝업으로 방해하지 않고 최상단 얇은 배너(터치 관통)와 HUD 수면 아이콘을 띄웁니다.
     * 활동이 종료되거나 안전한 전환 시점에 도달하면 대기 중인 전면 취침 케어를 제안합니다.
     */
    private fun checkNightContinuousBudget(now: Long) {
        val ambient = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).snapshot.value
        val naturalRestMs = TestCoachingPolicy.naturalRestMs(jevMode())
        val currentContinuousMs = if (jevMode()) {
            jev.sessionState("ALL")?.continuousMs ?: jev.state.value.context?.continuousMs ?: usageClock.usedMs
        } else {
            usageClock.usedMs
        }

        // 1. 자발적 휴식 또는 세션 리셋 확인 -> 수면 아이콘 및 경보 해제
        if (currentContinuousMs == 0L || usageClock.restMs >= naturalRestMs) {
            nightGentleAlertFired = false
            nightBedtimeCarePending = false
            if (com.example.itv.presentation.coaching.LongformDiagnosticHud.isShowing) {
                com.example.itv.presentation.coaching.LongformDiagnosticHud.setSleepingState(false)
            }
            if (com.example.itv.presentation.coaching.MiniMungOverlay.isShowing) {
                com.example.itv.presentation.coaching.MiniMungOverlay.setSleepingState(false)
            }
            return
        }

        // 2. 취침 후보 시간대(암실/야간 시간대) 및 취침 개입 설정 On 여부 검사
        if (!ambient.isBedtimeCandidate) return
        val coachingSettings = com.example.itv.infrastructure.coaching.UserCoachingSettingsStore.getInstance(this).loadSettings()
        if (!coachingSettings.bedtimeCareEnabled) return

        // 3. 야간 연속 사용 예산 산정 (테스트 환경: 30초, 정규 환경: 30분)
        val isTest = testMode()
        val nightBudgetMs = if (isTest) 30_000L else 30 * 60 * 1000L
        val remainingNightMs = (nightBudgetMs - currentContinuousMs).coerceAtLeast(0L)

        // 4. 남은 예산이 소진되었는지 확인 (Remaining == 0)
        if (remainingNightMs > 0L) return

        // 5. 현재 사용자가 게임, 롱폼 영상, 숏폼/댓글, 입력, 통화 등 몰입 중인지 판정
        if (isInActivePhoneOrVoipCall()) return
        val currentFg = JevObservationHub.foregroundPackage
        if (com.example.itv.infrastructure.observation.GeneralAppTracker.isFinancialPackage(currentFg)) return
        val isGamingOrDeferred = currentFg != JevSettings.YOUTUBE &&
            currentFg != JevSettings.INSTAGRAM &&
            com.example.itv.infrastructure.observation.GeneralAppTracker.isInterventionDeferredOrBlocked(currentFg)
        val isWatchingLongform = com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyWatchingLongform()
        val isWatchingShortsOrReels = YoutubeProbe.screenState() == 1 ||
            ReelsProbe.screenState() == 1 ||
            com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyInShortsOrComments() ||
            com.example.itv.infrastructure.observation.instagram.InstagramTracker.isActivelyInReelsCommentsOrStory()
        val isWriting = WritingGuard.blockReason() != null || observer.snapshot().isActivelyWriting()
        val isLandscape = isLandscapeNow()
        if (isLandscape) {
            landscapeDeferred = true
        }
        val isMidActivity = isGamingOrDeferred || isWatchingLongform || isWatchingShortsOrReels || isWriting || isLandscape

        if (isMidActivity) {
            // [비침해 배너 알림]: 게임·영상 플레이 중이므로 터치를 전혀 방해하지 않는 최상단 얇은 배너 + HUD 수면 모드 아이콘 변경
            if (!nightGentleAlertFired) {
                nightGentleAlertFired = true
                nightBedtimeCarePending = true
                val shown = com.example.itv.presentation.sleep.NightGentleAlertController.showGentleBanner(this, isTest)
                if (shown) {
                    deferredImmersionBannerTracker.recordExternalBannerShown(now)
                }
                com.example.itv.infrastructure.coaching.InterventionJournal.add(
                    this,
                    "night-gentle",
                    "야간 비침해 배너 알림 표시 (터치 무방해 배너 2.8초 + HUD 수면 강아지 아이콘 전환)"
                )
            }
        } else {
            // 활동이 끝났거나(로비/홈 복귀), 대기 중이던 취침 케어가 있다면 안전한 전환 시점에 모달 취침 케어 다이얼로그 제안
            if (nightBedtimeCarePending || !nightGentleAlertFired) {
                if (overlay == null && activeNotificationOfferId == null && !notificationChoiceSheetOpen &&
                    missionController.state.id == null && !retryVisible &&
                    !responseController.suppressed && !bedtimeCareController.isDialogShowing()
                ) {
                    nightBedtimeCarePending = false
                    nightGentleAlertFired = true
                    showPuppy(transition = true, forceNightBedtimeCare = true)
                }
            }
        }
    }

    /**
     * 주간·야간 구분 없이 개입 기준(Jev 확률 초과 또는 규칙 사용량 도달)을 넘겼지만
     * 게임·롱폼·숏폼·가로 전체화면 등 몰입 중이라 즉시 개입 팝업을 띄우지 못하고
     * 일정 시간(정규 3분, 테스트 15초) 이상 대기할 때,
     * 화면과 터치를 전혀 방해하지 않는 최상단 비침해 배너(터치 관통)를 표시합니다.
     */
    private fun checkDeferredImmersionBanner(nowElapsed: Long) {
        if (!running || !unlocked() || !CoachingAutoStart.enabled(this) || !com.example.itv.composition.CoachingAccess.ready(this)) {
            deferredImmersionBannerTracker.resetWaitingEpisode()
            return
        }
        if (overlay != null || activeNotificationOfferId != null ||
            completionView != null || missionController.state.id != null ||
            reactionInProgress || retryVisible || bedtimeCareController.isDialogShowing()
        ) {
            deferredImmersionBannerTracker.resetWaitingEpisode()
            return
        }
        if (responseController.suppressed ||
            (responseController.retryAt != null && nowElapsed < (responseController.retryAt ?: 0L))
        ) {
            deferredImmersionBannerTracker.resetWaitingEpisode()
            return
        }
        if (isNotificationOnlyActive() || !Settings.canDrawOverlays(this)) {
            deferredImmersionBannerTracker.resetWaitingEpisode()
            return
        }

        val isJev = jevMode()
        val naturalRestMs = TestCoachingPolicy.naturalRestMs(isJev)
        val currentContinuousMs = if (isJev) {
            jev.sessionState("ALL")?.continuousMs ?: jev.state.value.context?.continuousMs ?: usageClock.usedMs
        } else {
            usageClock.usedMs
        }
        if (currentContinuousMs == 0L || usageClock.restMs >= naturalRestMs) {
            deferredImmersionBannerTracker.resetAll()
            return
        }

        val isInterventionPending = if (isJev) {
            jev.hasTransferrableApproval()
        } else {
            usageClock.usedMs >= interventionMs
        }

        val currentFg = JevObservationHub.foregroundPackage
        val isProtectedOrExcludedScreen = WritingGuard.inAppForeground ||
            currentFg == null ||
            currentFg == packageName ||
            currentFg.startsWith("com.team.itv") ||
            currentFg.startsWith("com.example.itv") ||
            JevSettings.isLauncherPackage(currentFg) ||
            JevSettings.isExcludedSystemPackage(currentFg) ||
            JevSettings.isDocumentOrMessagingPackage(currentFg) ||
            com.example.itv.infrastructure.observation.GeneralAppTracker.isFinancialPackage(currentFg) ||
            isInActivePhoneOrVoipCall() ||
            WritingGuard.blockReason() != null ||
            observer.snapshot().isActivelyWriting()

        val immersionKind = if (isProtectedOrExcludedScreen) {
            null
        } else {
            val isGamingOrDeferred = currentFg != JevSettings.YOUTUBE &&
                currentFg != JevSettings.INSTAGRAM &&
                com.example.itv.infrastructure.observation.GeneralAppTracker.isInterventionDeferredOrBlocked(currentFg)
            val isWatchingLongform = currentFg == JevSettings.YOUTUBE &&
                com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyWatchingLongform()
            val isWatchingShortsOrReels = YoutubeProbe.screenState() == 1 ||
                ReelsProbe.screenState() == 1 ||
                (currentFg == JevSettings.YOUTUBE &&
                    com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyInShortsOrComments()) ||
                (currentFg == JevSettings.INSTAGRAM &&
                    com.example.itv.infrastructure.observation.instagram.InstagramTracker.isActivelyInReelsCommentsOrStory())
            val isLandscape = isLandscapeNow()
            when {
                isGamingOrDeferred -> com.example.itv.domain.coaching.DeferredImmersionKind.GAME_OR_MEDIA
                isWatchingLongform -> com.example.itv.domain.coaching.DeferredImmersionKind.LONGFORM
                isWatchingShortsOrReels -> com.example.itv.domain.coaching.DeferredImmersionKind.SHORTFORM
                isLandscape -> com.example.itv.domain.coaching.DeferredImmersionKind.LANDSCAPE
                else -> null
            }
        }

        val decision = deferredImmersionBannerTracker.evaluateTick(
            nowElapsedMs = nowElapsed,
            isInterventionPending = isInterventionPending,
            immersionKind = immersionKind,
            isTestMode = testMode(),
            isAnotherBannerShowing = com.example.itv.presentation.sleep.NightGentleAlertController.isBannerShowing
        ) ?: return

        val puppyBitmap = HudPuppyFaceRenderer.getFaceBitmap(
            this,
            com.example.itv.presentation.components.PuppyMood.SICK
        )
        val shown = com.example.itv.presentation.sleep.NightGentleAlertController.showGentleBanner(
            context = this,
            isTestMode = testMode(),
            customMessage = decision.message,
            switchHudToSleeping = false,
            iconBitmap = puppyBitmap,
            borderColorHex = "#88FBBF24",
            displayDurationMs = 3000L
        )
        if (shown) {
            val waitedSec = decision.waitedMs / 1000L
            InterventionJournal.add(
                this,
                "deferred-banner-${decision.occurrenceIndex}",
                "몰입 대기 비침해 배너 표시 (${decision.kind.label} · ${waitedSec}초 대기 · 터치 관통)"
            )
        }
    }

    /**
     * 취침 3번(10분 미루기) 선택 후의 화면 보호 승격 및 조기 해제/만료 시 1회 최종 체크인을 관리합니다.
     * - 비활성 상태(IDLE/FINALIZED)에서는 O(1) 즉시 반환하여 메인 스레드 부하 0.
     * - 블루라이트(웜필터) 유지 10분 경과 -> 팝업 없이 흑백 자동 승격 + 2.8초 비침해 배너.
     * - 조기 수동 해제(2분 뒤) 또는 흑백 10분 경과 -> 하룻밤 최대 1회 최종 체크인 모달(최대 총 2회 상한).
     */
    private fun checkBedtimeSnooze(nowElapsed: Long, fromTransition: Boolean): Boolean {
        if (!running || !bedtimeSnoozeTracker.isActive()) return false
        if (!unlocked()) return false

        // 사용자가 알림창 대신 안드로이드 시스템 설정에서 직접 흑백/색상 보정을 끈 경우도 5초 간격으로 감지
        if (bedtimeSnoozeTracker.phase == com.example.itv.domain.sleep.BedtimeSnoozePhase.SNOOZING &&
            !WritingGuard.inAppForeground &&
            nowElapsed - lastGrayscaleExternalSyncElapsed >= 5_000L
        ) {
            lastGrayscaleExternalSyncElapsed = nowElapsed
            com.example.itv.infrastructure.sleep.GrayscaleOverlayController
                .getInstance(this)
                .syncSystemStateIfExternallyDisabled()
        }

        return when (val action = bedtimeSnoozeTracker.evaluateTick(nowElapsed, testMode())) {
            com.example.itv.domain.sleep.BedtimeSnoozeAction.None -> false

            com.example.itv.domain.sleep.BedtimeSnoozeAction.EscalateToGrayscaleWithBanner -> {
                val switched = bedtimeCareController.startGrayscaleMode(
                    forceManual = false,
                    snoozeNote = "취침 10분 경과 · 흑백 모드로 자동 전환됨 · 알림창 버튼으로 복원",
                    silentToast = true,
                )
                if (switched && !isNotificationOnlyActive() && Settings.canDrawOverlays(this)) {
                    val bannerShown = com.example.itv.presentation.sleep.NightGentleAlertController.showGentleBanner(
                        context = this,
                        isTestMode = testMode(),
                        customMessage = if (testMode()) {
                            "🌙 20초 경과 · 눈 보호를 위해 흑백 모드로 전환했어요"
                        } else {
                            "🌙 약속한 10분이 지났어요 · 눈 보호를 위해 흑백 모드로 전환했어요"
                        }
                    )
                    if (bannerShown) {
                        deferredImmersionBannerTracker.recordExternalBannerShown(nowElapsed)
                    }
                }
                InterventionJournal.add(this, "bedtime-snooze", "취침 미루기 만료 · 블루라이트 → 흑백 모드 자동 승격")
                com.example.itv.composition.CoachingAccess.state(this, "취침 미루기 10분 경과 · 흑백 모드 자동 전환")
                true
            }

            is com.example.itv.domain.sleep.BedtimeSnoozeAction.TriggerFinalCheckIn -> {
                if (isInActivePhoneOrVoipCall()) return false
                if (overlay != null || activeNotificationOfferId != null || notificationChoiceSheetOpen ||
                    completionView != null ||
                    missionController.state.id != null || bedtimeCareController.isDialogShowing()
                ) return false
                if (WritingGuard.blockReason() != null || observer.snapshot().isActivelyWriting()) return false

                val fg = JevObservationHub.foregroundPackage
                if (WritingGuard.inAppForeground || fg == null ||
                    fg == packageName || fg.startsWith("com.team.itv") || fg.startsWith("com.example.itv") ||
                    JevSettings.isLauncherPackage(fg) ||
                    JevSettings.isDocumentOrMessagingPackage(fg) ||
                    com.example.itv.infrastructure.observation.GeneralAppTracker.isFinancialPackage(fg)
                ) return false

                if (isLandscapeNow()) {
                    landscapeDeferred = true
                    return false
                }

                // 숏폼/영상/SNS/게임 사용 중 우선 표시, 일반 앱에서는 전환 시점이나 짧은 유예 후 표시
                val tier = com.example.itv.infrastructure.observation.UsageWeightResolver.resolveTier(fg)
                val isDistractingOrVideo = tier != com.example.itv.domain.coaching.UsageWeightTier.LOW_1_TO_3 ||
                    fg == JevSettings.YOUTUBE || fg == JevSettings.INSTAGRAM
                val waitedMs = (nowElapsed - bedtimeSnoozeTracker.finalCheckInBecameDueAtMs).coerceAtLeast(0L)
                val graceMs = com.example.itv.domain.sleep.BedtimeSnoozeTracker.nonDistractingGraceMs(testMode())
                if (!fromTransition && !isDistractingOrVideo && waitedMs < graceMs) {
                    return false
                }

                val notificationOnly = isNotificationOnlyActive()
                if (notificationOnly || !Settings.canDrawOverlays(this)) {
                    bedtimeSnoozeTracker.onFinalCheckInShown()
                    postFinalBedtimeCheckInNotification(action.reason)
                    InterventionJournal.add(this, "bedtime-final", "취침 최종 체크인 알림 전송 (${action.reason.name})")
                    return true
                }

                bedtimeSnoozeTracker.onFinalCheckInShown()
                InterventionJournal.add(this, "bedtime-final", "취침 최종 체크인 표시 (${action.reason.name})")
                bedtimeCareController.showFinalBedtimeCheckInDialog(reason = action.reason) { choice ->
                    responseController.offered = false
                    markSessionSuppressed()
                    responseController.retryAt = null
                    val label = when (choice) {
                        com.example.itv.domain.sleep.BedtimeFinalCheckInChoice.RE_ENABLE_GRAYSCALE -> "흑백 모드 다시 켜기"
                        com.example.itv.domain.sleep.BedtimeFinalCheckInChoice.SLEEP_NOW -> "화면 끄고 잠들기"
                        com.example.itv.domain.sleep.BedtimeFinalCheckInChoice.DISMISS_TONIGHT -> "오늘 밤 알림 끄기"
                    }
                    InterventionJournal.add(this, "bedtime-final", "취침 최종 체크인 선택: $label")
                    com.example.itv.composition.CoachingAccess.state(this, "취침 최종 체크인 · $label")
                }
                true
            }
        }
    }

    private fun postFinalBedtimeCheckInNotification(reason: com.example.itv.domain.sleep.BedtimeFollowUpReason) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val title = if (reason == com.example.itv.domain.sleep.BedtimeFollowUpReason.EARLY_FILTER_RELEASE) {
            "🌙 화면 보호가 해제되었어요"
        } else {
            "🌙 약속한 10분이 지났어요"
        }
        val body = if (reason == com.example.itv.domain.sleep.BedtimeFollowUpReason.EARLY_FILTER_RELEASE) {
            "야간 밝은 화면은 수면을 방해해요. 오늘 밤 마지막 안내예요, 이제 눈을 쉬어볼까요?"
        } else {
            "오늘 밤은 여기까지 하고 잠자리에 들어볼까요? (오늘 밤 마지막 안내)"
        }
        try {
            nm.notify(
                7106,
                Notification.Builder(this, com.example.itv.composition.CoachingAccess.ALERT)
                    .setSmallIcon(R.drawable.ic_coaching_notification)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(Notification.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .build()
            )
        } catch (_: Exception) {}
    }

    private fun syncLatestDirectGestureToPassiveTracker() {
        val gestureElapsed = latestDirectGestureElapsedMs
        val gestureWall = latestDirectGestureWallMs
        if (gestureElapsed > lastConsumedDirectGestureElapsedMs && gestureWall > 0L) {
            lastConsumedDirectGestureElapsedMs = gestureElapsed
            passiveSleepTracker.onUserInteraction(gestureElapsed, gestureWall, testMode())
        }
    }

    private fun dismissPassiveSleepPromptIfShowing() {
        passivePromptVisible = false
        if (bedtimeCareController.isAreYouAsleepShowing()) {
            bedtimeCareController.dismissAreYouAsleepPrompt()
        }
    }

    private fun onDirectGestureWhilePassivePromptShowing(nowElapsedMs: Long, nowWallMs: Long) {
        if (!passivePromptVisible && !bedtimeCareController.isAreYouAsleepShowing()) return
        dismissPassiveSleepPromptIfShowing()
        lastConsumedDirectGestureElapsedMs = nowElapsedMs
        passiveSleepTracker.onPromptDismissedAwake(nowElapsedMs, nowWallMs, testMode())
        InterventionJournal.add(this, "passive-sleep", "사용자 터치 감지 · 수면 확인 취소 (45분 유예)")
    }

    private fun isInActivePhoneOrVoipCall(): Boolean {
        return try {
            val am = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager ?: return false
            val mode = am.mode
            mode == android.media.AudioManager.MODE_IN_CALL ||
                mode == android.media.AudioManager.MODE_IN_COMMUNICATION ||
                mode == android.media.AudioManager.MODE_RINGTONE
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Tracks nighttime passive screen-on stillness (e.g. falling asleep to a long-form video).
     * Runs O(1) only while outside ITV and unlocked, so it adds zero overhead inside the app.
     */
    private fun checkPassiveSleep(nowElapsedMs: Long, using: Boolean, isWriting: Boolean) {
        if (!running || !using || isWriting) return
        if (isInActivePhoneOrVoipCall()) return

        syncLatestDirectGestureToPassiveTracker()

        val ambient = com.example.itv.infrastructure.observation.LightAndBrightnessTracker
            .getInstance(this).snapshot.value
        val coachingSettings = com.example.itv.infrastructure.coaching.UserCoachingSettingsStore
            .getInstance(this).settings.value

        val isBedtimeWindow = ambient.isBedtimeCandidate ||
            (!ambient.hasWokenUpFromSleep && ambient.bedtimePhase == com.example.itv.infrastructure.observation.BedtimePhase.PAST_BEDTIME)
        val isDarkAmbient = ambient.lux == null || ambient.lux <= 25f
        val isDimIndoorAmbient = !isDarkAmbient && ambient.lux != null && ambient.lux <= 80f
        val busy = overlay != null ||
            completionView != null ||
            missionController.state.id != null ||
            reactionInProgress ||
            bedtimeCareController.isDialogShowing()

        val nowWall = System.currentTimeMillis()
        when (
            val action = passiveSleepTracker.evaluateTick(
                nowElapsedMs = nowElapsedMs,
                nowWallMs = nowWall,
                isBedtimeWindow = isBedtimeWindow,
                isStationary = ambient.isStationary,
                isDarkAmbient = isDarkAmbient,
                allowAutoLockPrompt = coachingSettings.bedtimeCareEnabled,
                isOverlayOrModalBusy = busy,
                isTestMode = testMode(),
                isDimIndoorAmbient = isDimIndoorAmbient,
            )
        ) {
            com.example.itv.domain.sleep.PassiveSleepAction.None -> Unit
            is com.example.itv.domain.sleep.PassiveSleepAction.ShowAreYouAsleepPrompt -> {
                passivePromptVisible = true
                InterventionJournal.add(this, "passive-sleep", "야간 무조작 정지 감지 · 30초 수면 확인 표시")
                bedtimeCareController.showAreYouAsleepPrompt(
                    countdownMs = action.countdownMs,
                    onUserAwake = {
                        passivePromptVisible = false
                        val eNow = SystemClock.elapsedRealtime()
                        val wNow = System.currentTimeMillis()
                        lastConsumedDirectGestureElapsedMs = eNow
                        passiveSleepTracker.onPromptDismissedAwake(eNow, wNow, testMode())
                        InterventionJournal.add(this, "passive-sleep", "수면 확인 취소 · 계속 시청 (45분 유예)")
                    },
                    onAutoLock = {
                        passivePromptVisible = false
                        val eNow = SystemClock.elapsedRealtime()
                        val wNow = System.currentTimeMillis()
                        val locked = com.example.itv.infrastructure.observation.accessibility.WritingGuardService.lockScreen()
                        if (locked) {
                            val episode = passiveSleepTracker.onAutoLockTriggered(eNow, wNow, testMode())
                            if (episode != null) {
                                com.example.itv.infrastructure.sleep.PassiveSleepEpisodeStore.recordEpisode(
                                    context = this,
                                    episode = episode,
                                    nowWallMs = wNow
                                )
                            }
                            bedtimeSnoozeTracker.reset()
                            nightBedtimeCarePending = false
                            InterventionJournal.add(this, "passive-sleep", "무응답 자동 화면 잠금 완료 · 입면 시각 보정 저장")
                        } else {
                            passiveSleepTracker.onAutoLockFailed(eNow, testMode())
                            InterventionJournal.add(this, "passive-sleep", "자동 잠금 미지원 · 화면 꺼짐 시 사후 역추적 대기")
                        }
                    },
                    onManualSleepNow = {
                        passivePromptVisible = false
                        val eNow = SystemClock.elapsedRealtime()
                        val wNow = System.currentTimeMillis()
                        val locked = com.example.itv.infrastructure.observation.accessibility.WritingGuardService.lockScreen()
                        if (locked) {
                            val episode = passiveSleepTracker.onAutoLockTriggered(eNow, wNow, testMode())
                            if (episode != null) {
                                com.example.itv.infrastructure.sleep.PassiveSleepEpisodeStore.recordEpisode(
                                    context = this,
                                    episode = episode,
                                    nowWallMs = wNow
                                )
                            }
                            bedtimeSnoozeTracker.reset()
                            nightBedtimeCarePending = false
                        } else {
                            passiveSleepTracker.onAutoLockFailed(eNow, testMode())
                        }
                        InterventionJournal.add(this, "passive-sleep", "수면 확인에서 즉시 화면 끄기 선택")
                    }
                )
            }
        }
    }
    // Read-only diagnostics: never advances the clock or changes coaching decisions.
    private fun publishDiagnostics() {
        val now = SystemClock.elapsedRealtime()
        if (jevMode()) {
            val sample = jev.state.value
            val allContinuous = jev.sessionState("ALL")?.continuousMs ?: 0L
            val liveContinuous = if (allContinuous > 0L) allContinuous else usageClock.usedMs
            val displayedPkg = sample.context?.packageName ?: if (YoutubeProbe.screenState() == 1) "YouTube 쇼츠" else if (YoutubeProbe.screenState() == 0) "YouTube" else if (ReelsProbe.screenState() == 1) "Instagram 릴스" else "스마트폰 일반 사용"
            val diagStatus = if (isLandscapeNow() && (landscapeDeferred || jev.hasTransferrableApproval())) {
                "가로 모드 사용 중 · 세로 전환 시 개입 대기"
            } else {
                sample.status
            }
            DeveloperStatus.value = DeveloperSnapshot(now, running, liveContinuous, usageClock.restMs,
                jev.store.settings.value.continuousSeconds * 1000L, TestCoachingPolicy.naturalRestMs(jevMode()),
                0L, displayedPkg, diagStatus)
            return
        }
        val guard = WritingGuard.blockReason()
        val youtube = YoutubeProbe.screenState()
        val reels = ReelsProbe.screenState()
        val ytLongform = com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyWatchingLongform()
        val ytShortsOrComments = youtube == 1 || com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyInShortsOrComments()
        val genDeferred = com.example.itv.infrastructure.observation.GeneralAppTracker.blockingOrWaitingReason(JevObservationHub.foregroundPackage)
        val screen = when {
            WritingGuard.inAppForeground -> "ITV 내부 화면 (접근성 휴면)"
            !WritingGuard.connected || now - WritingGuard.checkedAt > 3000L -> "판별 불가 · 접근성 관측 없음/지연"
            ytShortsOrComments -> "확인된 YouTube 쇼츠/댓글"
            ytLongform -> "확인된 YouTube 롱폼 시청 중"
            reels == 1 -> "확인된 Instagram 릴스"
            genDeferred != null -> "개입 대기/보류 앱 ($genDeferred)"
            youtube == -1 || reels == -1 -> "숏폼 여부 판별 불가"
            else -> "확인된 릴스·쇼츠·롱폼 아님"
        }
        val decision = when {
            !running -> "코칭 서비스 중지"
            !unlocked() -> "화면 꺼짐/잠금 · 시계 일시정지"
            responseController.suppressed -> "쉬기/닫기 선택 · 현재 구간 재제안 안 함"
            overlay != null -> "개입 표시 중 · 선택 대기"
            responseController.offered -> com.example.itv.composition.CoachingAccess.status(this, "표시 요청 처리됨")
            guard != null -> guard
            isLandscapeNow() && landscapeDeferred -> "가로 모드 사용 중 · 세로 전환 시 개입 대기"
            safeSince == null || now - (safeSince ?: now) < 5000L -> "안전 상태 5초 확인 중"
            responseController.retryAt != null && now < (responseController.retryAt ?: now) -> "나중에 선택 · 재평가 대기"
            usageClock.usedMs < interventionMs -> "누적 사용시간 조건 미충족"
            ytShortsOrComments -> "다음 쇼츠 전환 대기"
            ytLongform -> "롱폼 영상 종료·전환 대기"
            genDeferred != null -> "개입 가능 전환 대기 ($genDeferred)"
            youtube == -1 -> "YouTube/현재 화면 확인 불가 · 보류"
            reels == 1 -> "다음 릴스 전환 대기"
            reels == -1 -> "현재 화면 판별 불가 · 보류"
            else -> "조건 재확인/표시 처리 중"
        }
        DeveloperStatus.value = DeveloperSnapshot(now, running, usageClock.usedMs,
            usageClock.restMs, interventionMs, TestCoachingPolicy.naturalRestMs(jevMode()),
            ((responseController.retryAt ?: now) - now).coerceAtLeast(0L), screen, decision)
    }
    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        instanceRef = java.lang.ref.WeakReference(this)
        com.example.itv.composition.CoachingAccess.channels(this)
        MissionStats.recoverInterrupted(this)
        ReelsProbe.onTransition = { handler.post { onReelsTransition() } }
        YoutubeProbe.coachingObservation = true
        YoutubeProbe.clearBaseline()
        YoutubeProbe.onTransition = { handler.post { onYoutubeTransition() } }
        com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.onLongformTransition = { event ->
            handler.post { onYoutubeLongformTransition(event) }
        }
        com.example.itv.infrastructure.observation.instagram.InstagramTracker.onInstagramTransition = { event ->
            handler.post { onInstagramModeTransition(event) }
        }
        com.example.itv.infrastructure.observation.GeneralAppTracker.onGeneralAppEligibleTransition = { event ->
            handler.post { onGeneralAppEligibleTransition(event) }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(receiver, filter)
        }
        receiverRegistered = true
        wasLandscape = isLandscapeNow()
        com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).start()
        val grayscaleCtrl = com.example.itv.infrastructure.sleep.GrayscaleOverlayController.getInstance(this)
        grayscaleCtrl.onManualDisabledListener = {
            handler.post {
                val movedToPending = bedtimeSnoozeTracker.onManualFilterReleased(
                    nowElapsedMs = SystemClock.elapsedRealtime(),
                    isTestMode = testMode()
                )
                if (movedToPending) {
                    val delayLabel = if (testMode()) "10초" else "2분"
                    InterventionJournal.add(this, "bedtime-snooze", "취침 화면 보호 조기 해제 감지 · ${delayLabel} 뒤 최종 1회 체크인 예약")
                    com.example.itv.composition.CoachingAccess.state(this, "취침 화면 보호 조기 해제 · ${delayLabel} 뒤 1회 재안내 예정")
                }
            }
        }
        grayscaleCtrl.onAmbientAutoRecoveredListener = {
            handler.post { bedtimeSnoozeTracker.onAmbientLightRecovered() }
        }
        runCatching {
            val authListener = com.google.firebase.auth.FirebaseAuth.AuthStateListener {
                handler.post { syncFriendKnockListener() }
            }
            friendKnockAuthListener = authListener
            com.google.firebase.auth.FirebaseAuth.getInstance().addAuthStateListener(authListener)
        }
        syncFriendKnockListener()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nowLandscape = isLandscapeNow(newConfig)
        val returnedToPortrait = wasLandscape && !nowLandscape
        val enteredLandscape = !wasLandscape && nowLandscape
        wasLandscape = nowLandscape
        if (returnedToPortrait && running) {
            handler.removeCallbacks(portraitReturnRunnable)
            handler.postDelayed(portraitReturnRunnable, 350L)
        } else if (enteredLandscape && running) {
            handler.removeCallbacks(portraitReturnRunnable)
            onOrientationEnteredLandscape()
        }
        if (running && persistentRestHudActive) {
            handler.post { syncPersistentRestMissionHud() }
        }
    }

    /**
     * 세로 모드에서 이미 오버레이가 떠 있던 중 사용자가 화면을 가로로 회전하면
     * 세로 좌표계 드롭 영역/경계가 깨지지 않도록 안전하게 보류하고 세로 복귀 시 다시 표시합니다.
     * (강한 개입·미션 카드·드래그 조작 중에는 강제 종료하지 않음)
     */
    private fun onOrientationEnteredLandscape() {
        if (!running || !isLandscapeNow()) return
        val currentOverlay = overlay ?: return
        if (overlayFactory.isStrong(currentOverlay) || reactionInProgress || puppyInteracting) return
        if (retryVisible) {
            retryPending = true
            landscapeDeferred = true
            removeOverlay(preserveForAppSwitch = true)
            return
        }
        if (offerIsPreIntervention || offerIsFriendKnock) {
            landscapeDeferred = true
            removeOverlay(preserveForAppSwitch = true)
            return
        }
        val isJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
        if (isJev) {
            jev.transferOnAppSwitch()
        } else {
            waitingTransition = true
        }
        landscapeDeferred = true
        removeOverlay(preserveForAppSwitch = true)
    }

    /**
     * 가로 모드에서 유예되었던 개입(재시도, 취침 케어, Jev/규칙 본 개입, 사전 개입)을
     * 세로 모드로 복귀한 직후 레이아웃이 안정되면 자동으로 실행합니다.
     */
    private fun onOrientationReturnedToPortrait() {
        val hadDeferred = landscapeDeferred
        landscapeDeferred = false
        if (!running || isLandscapeNow() || !unlocked()) return
        if (overlay != null || completionView != null ||
            missionController.state.id != null || bedtimeCareController.isDialogShowing()
        ) return
        if (tryShowPendingFriendKnock()) return
        if (bedtimeSnoozeTracker.isFinalCheckInDue()) {
            if (checkBedtimeSnooze(SystemClock.elapsedRealtime(), fromTransition = true)) return
        }
        if (retryPending) {
            checkRetry(transition = true)
            return
        }
        if (nightBedtimeCarePending && !responseController.suppressed) {
            nightBedtimeCarePending = false
            showPuppy(transition = true, forceNightBedtimeCare = true)
            return
        }
        if (responseController.offered || responseController.suppressed) return
        val now = SystemClock.elapsedRealtime()
        if (responseController.retryAt != null && now < (responseController.retryAt ?: 0L)) return

        if (jevMode()) {
            val fg = JevObservationHub.foregroundPackage
            if (jev.hasTransferrableApproval() || jev.canShow(transition = true)) {
                jev.promotePendingTransfer(fg)
                showPuppy(transition = true)
            }
        } else if (hadDeferred || waitingTransition || waitingYoutube) {
            if (observeUsage() && WritingGuard.blockReason() == null) {
                val safeAt = safeSince
                if (safeAt != null && now - safeAt >= 5000L && usageClock.usedMs >= interventionMs) {
                    showPuppy(transition = true)
                }
            }
        }
        if (overlay == null && !bedtimeCareController.isDialogShowing()) {
            maybeShowContextualPreIntervention(now, transition = true)
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            com.example.itv.composition.CoachingAccess.setDeveloperAutoEnabled(this, false)
            stopSelf(); return START_NOT_STICKY
        }
        if (intent?.action == ACTION_NOTIFICATION_SHEET_OPENED) {
            onNotificationChoiceSheetOpened()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_NOTIFICATION_DISMISSED) {
            onNotificationOfferDismissed(intent.getStringExtra(EXTRA_OFFER_ID))
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_NOTIFICATION_CHOICE) {
            val offerId = intent.getStringExtra(EXTRA_OFFER_ID)
            val choice = intent.getStringExtra(EXTRA_CHOICE) ?: "닫기"
            val durationOpt = com.example.itv.domain.coaching.RestDurationOption.fromNameOrNull(
                intent.getStringExtra(EXTRA_DURATION_OPTION)
            )
            handleNotificationChoice(offerId, choice, durationOpt)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_BEDTIME_CARE_OUTCOME) {
            val offerId = intent.getStringExtra(EXTRA_OFFER_ID)
            val outcome = intent.getStringExtra(EXTRA_BEDTIME_OUTCOME)
                ?.let { name -> runCatching { com.example.itv.domain.sleep.BedtimeChoiceOutcome.valueOf(name) }.getOrNull() }
                ?: com.example.itv.domain.sleep.BedtimeChoiceOutcome.DISMISSED
            handleNotificationBedtimeCareOutcome(offerId, outcome)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_TRIGGER_FRIEND_KNOCK_TEST) {
            val senderName = intent.getStringExtra(EXTRA_KNOCK_SENDER_NAME) ?: "지은"
            if (!foregroundStarted) {
                try {
                    val open = PendingIntent.getActivity(this, 7100, Intent(this, com.example.itv.presentation.permissions.PermissionSettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    val stop = PendingIntent.getService(this, 7101, Intent(this, CoachingMonitorService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    val notification = Notification.Builder(this, com.example.itv.composition.CoachingAccess.MONITOR)
                        .setSmallIcon(R.drawable.ic_coaching_notification)
                        .setContentTitle("강아지 휴식 제안 켜짐")
                        .setContentText("친구 똑똑 테스트 동작 중")
                        .setContentIntent(open).setOngoing(true)
                        .addAction(Notification.Action.Builder(null, "감시 중지", stop).build()).build()
                    if (Build.VERSION.SDK_INT >= 34) startForeground(7101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                    else startForeground(7101, notification)
                    foregroundStarted = true
                } catch (_: Exception) {}
            }
            triggerLocalTestFriendKnock(senderName)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_TRIGGER_TEST) {
            val forceStrong = intent.getBooleanExtra(EXTRA_FORCE_STRONG, false)
            val delayMs = intent.getLongExtra(EXTRA_DELAY_MS, 0L)
            val customReasons = intent.getStringArrayListExtra(EXTRA_CUSTOM_REASONS)
            val intensityOverride = intent.getStringExtra(EXTRA_INTENSITY_OVERRIDE)
                ?.let { name -> runCatching { CharacterIntensity.valueOf(name) }.getOrNull() }
            val toneOverride = intent.getStringExtra(EXTRA_TONE_OVERRIDE)
                ?.let { name -> runCatching { com.example.itv.domain.coaching.CoachingTone.valueOf(name) }.getOrNull() }
            if (!foregroundStarted) {
                try {
                    val open = PendingIntent.getActivity(this, 7100, Intent(this, com.example.itv.presentation.permissions.PermissionSettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    val stop = PendingIntent.getService(this, 7101, Intent(this, CoachingMonitorService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    val notification = Notification.Builder(this, com.example.itv.composition.CoachingAccess.MONITOR)
                        .setSmallIcon(R.drawable.ic_coaching_notification)
                        .setContentTitle("강아지 휴식 제안 켜짐")
                        .setContentText("개입 테스트 모드 동작 중")
                        .setContentIntent(open).setOngoing(true)
                        .addAction(Notification.Action.Builder(null, "감시 중지", stop).build()).build()
                    if (Build.VERSION.SDK_INT >= 34) startForeground(7101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                    else startForeground(7101, notification)
                    foregroundStarted = true
                } catch (_: Exception) {}
            }
            if (delayMs > 0) {
                handler.postDelayed(
                    { triggerTestIntervention(forceStrong, customReasons, intensityOverride, toneOverride) },
                    delayMs
                )
            } else {
                triggerTestIntervention(forceStrong, customReasons, intensityOverride, toneOverride)
            }
            return START_NOT_STICKY
        }
        if (!CoachingAutoStart.enabled(this) || !com.example.itv.composition.CoachingAccess.ready(this)) { stopSelf(); return START_NOT_STICKY }
        if (running) return START_NOT_STICKY
        try {
            val open = PendingIntent.getActivity(this, 7100, Intent(this, com.example.itv.presentation.permissions.PermissionSettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val stop = PendingIntent.getService(this, 7101, Intent(this, CoachingMonitorService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification = Notification.Builder(this, com.example.itv.composition.CoachingAccess.MONITOR)
                .setSmallIcon(R.drawable.ic_coaching_notification)
                .setContentTitle("강아지 휴식 제안 켜짐")
                .setContentText(if (jevMode()) "숏폼 관측 · Jev 조건 판단 · 눌러서 관리" else "휴식 이후 누적 사용 ${interventionMs / 1000L}초 감지 · 눌러서 관리")
                .setContentIntent(open).setOngoing(true)
                .addAction(Notification.Action.Builder(null, "감시 중지", stop).build()).build()
            if (Build.VERSION.SDK_INT >= 34) startForeground(7101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(7101, notification)
            foregroundStarted = true
        } catch (_: Exception) {
            com.example.itv.composition.CoachingAccess.state(this, "전경 서비스 실행 실패"); stopSelf(); return START_NOT_STICKY
        }
        usageClock.clear(); resetOfferState(); running = true
        if (JevFeature.available()) jev.start()
        observeUsage()
        handler.removeCallbacks(tick); handler.post(tick)
        return START_NOT_STICKY
    }

    fun triggerTestIntervention(
        forceStrong: Boolean = false,
        customReasons: List<String>? = null,
        intensityOverride: CharacterIntensity? = null,
        toneOverride: com.example.itv.domain.coaching.CoachingTone? = null
    ) {
        val notificationOnly = isNotificationOnlyActive()
        if (!notificationOnly && !Settings.canDrawOverlays(this)) {
            com.example.itv.presentation.components.ItvToast.warning(this, "다른 앱 위에 표시 권한을 먼저 허용해 주세요")
            return
        }
        if (notificationOnly && !com.example.itv.composition.CoachingAccess.notifications(this)) {
            com.example.itv.presentation.components.ItvToast.warning(this, "알림 권한을 먼저 허용해 주세요")
            return
        }
        val currentFg = JevObservationHub.foregroundPackage
        if (com.example.itv.infrastructure.observation.GeneralAppTracker.isFinancialPackage(currentFg)) {
            com.example.itv.presentation.components.ItvToast.info(this, "금융·뱅킹 앱을 쓰는 동안에는 방해하지 않아요")
            return
        }
        removeOverlay()
        clearNotificationOffer()
        dismissCompletion()
        val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
        val ambient = tracker.snapshot.value
        val reasons = if (!customReasons.isNullOrEmpty()) {
            customReasons
        } else {
            com.example.itv.domain.coaching.InterventionReasonResolver.resolveReasons(
                isJev = false,
                jevContext = null,
                continuousUsedMs = 1_800_000L,
                ambient = ambient,
                shortformAppName = null
            )
        }
        val effectiveIntensity = intensityOverride
            ?: if (forceStrong) CharacterIntensity.STRONG else getEffectiveIntensity()
        lastOfferedIntensity = effectiveIntensity
        val isStrong = effectiveIntensity == CharacterIntensity.STRONG
        val showLateWake = shouldShowLateWakeOption(ambient)
        val rec = prepareDurationOptions(ambient, ambient.posture, isStrong = isStrong)
        if (notificationOnly) {
            val coachingSettings = com.example.itv.infrastructure.coaching.UserCoachingSettingsStore.getInstance(this).loadSettings()
            val offerId = "test-" + java.util.UUID.randomUUID().toString().take(4)
            offerFromJev = false
            offerIsPreIntervention = false
            responseController.offered = true
            waitingTransition = false
            waitingYoutube = false
            responseController.offerId = offerId
            responseController.deadline = SystemClock.elapsedRealtime() + 60_000L
            postNotificationCoachingOffer(
                offerId = offerId,
                reasons = reasons,
                recommendation = rec,
                tone = toneOverride ?: coachingSettings.tone,
                intensity = effectiveIntensity,
                showLateWakeOption = showLateWake,
                requiredRestSeconds = selectedDurationOption.durationSeconds(testMode()),
                defaultDurationOption = selectedDurationOption,
                durationRecommendations = currentDurationOptions,
                useTestModeDurations = testMode(),
            )
            handler.removeCallbacks(offerTimeout)
            handler.postDelayed(offerTimeout, 60_000L)
            com.example.itv.presentation.components.ItvToast.info(
                this,
                "상단 알림을 보냈어요. 알림을 눌러 휴식 방법을 골라 보세요"
            )
            return
        }
        val (root, params) = overlayFactory.offer(
            onChoice = ::onChoice,
            reasons = reasons,
            intensityOverride = effectiveIntensity,
            toneOverride = toneOverride,
            recommendation = rec,
            showLateWakeOption = showLateWake
        )
        try {
            wm.addView(root, params); overlay = root; offerFromJev = false
            responseController.offered = true; waitingTransition = false; waitingYoutube = false
            responseController.offerId = "test-" + java.util.UUID.randomUUID().toString().take(4)
            overlayFactory.attachControls(
                root = root,
                onReady = { resetOfferTimeout("테스트 애니메이션 완료") },
                onInteraction = { isInteracting -> onPuppyInteractionStateChanged(isInteracting) }
            )
            handler.removeCallbacks(offerTimeout); handler.postDelayed(offerTimeout, 30_000L)
            if (isStrong || rec.isFacedownRequired) {
                val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
                tracker.onFacedownDetectedWhileScreenOn = {
                    handler.post {
                        if (overlay === root) {
                            val offerId = responseController.offerId ?: java.util.UUID.randomUUID().toString().take(8)
                            startRestMission(offerId)
                            removeOverlay()
                            missionController.refreshStartDeadline(SystemClock.elapsedRealtime(), missionFromJev)
                        }
                        val locked = com.example.itv.infrastructure.observation.accessibility.WritingGuardService.lockScreen()
                        if (!locked) {
                            android.widget.Toast.makeText(
                            applicationContext,
                            com.example.itv.presentation.components.ItvFeedbackCopy.FACEDOWN_DETECTED_LOCK_FALLBACK,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        }
                    }
                }
                tracker.startFacedownMonitoring()
            }
        } catch (_: Exception) {
            removeOverlay()
        }
    }

    private fun onYoutubeTransition() {
        onUserActivity("YouTube 쇼츠 전환")
        if (running && bedtimeSnoozeTracker.isFinalCheckInDue()) {
            if (checkBedtimeSnooze(SystemClock.elapsedRealtime(), fromTransition = true)) return
        }
        if (retryPending) { checkRetry(true); return }
        if (!running || responseController.offered || responseController.suppressed || bedtimeCareController.isDialogShowing()) return
        val now = SystemClock.elapsedRealtime()
        if (responseController.retryAt != null && now < (responseController.retryAt ?: 0L)) return
        if (nightBedtimeCarePending) {
            nightBedtimeCarePending = false
            showPuppy(transition = true, forceNightBedtimeCare = true)
            return
        }
        if (jevMode()) {
            val hasApproval = jev.hasTransferrableApproval()
            if (running && hasApproval) {
                jev.promotePendingTransfer(JevSettings.YOUTUBE)
                showPuppy(transition = true)
            }
            if (overlay == null && !bedtimeCareController.isDialogShowing()) {
                maybeShowContextualPreIntervention(now, transition = true)
            }
            return
        }
        if (!waitingYoutube) {
            maybeShowContextualPreIntervention(now, transition = true)
            return
        }
        if (!observeUsage() || !waitingYoutube) return
        if (WritingGuard.blockReason() != null) { safeSince = null; return }
        val safeAt = safeSince ?: return
        if (now - safeAt < 5000L || usageClock.usedMs < interventionMs) return
        if (YoutubeProbe.screenState() != 1 || !CoachingAutoStart.enabled(this)) return
        showPuppy(transition = true)
    }
    private fun onYoutubeLongformTransition(event: com.example.itv.infrastructure.observation.youtube.LongformTransitionEvent) {
        onUserActivity("YouTube 롱폼 전환 (${event.eventType})")
        if (running && bedtimeSnoozeTracker.isFinalCheckInDue()) {
            if (checkBedtimeSnooze(SystemClock.elapsedRealtime(), fromTransition = true)) return
        }
        if (retryPending) { checkRetry(true); return }
        if (!running || responseController.offered || responseController.suppressed || bedtimeCareController.isDialogShowing()) return
        val now = SystemClock.elapsedRealtime()
        if (responseController.retryAt != null && now < (responseController.retryAt ?: 0L)) return
        if (nightBedtimeCarePending) {
            nightBedtimeCarePending = false
            showPuppy(transition = true, forceNightBedtimeCare = true)
            return
        }
        if (jevMode()) {
            val hasApproval = jev.hasTransferrableApproval()
            if (running && hasApproval) {
                jev.promotePendingTransfer(JevSettings.YOUTUBE)
                showPuppy(transition = true)
            }
            if (overlay == null && !bedtimeCareController.isDialogShowing()) {
                maybeShowContextualPreIntervention(now, transition = true)
            }
            return
        }
        if (!waitingTransition && !waitingYoutube) {
            maybeShowContextualPreIntervention(now, transition = true)
            return
        }
        if (!observeUsage() || (!waitingTransition && !waitingYoutube)) return
        val safeAt = safeSince ?: return
        if (WritingGuard.blockReason() != null) { safeSince = null; return }
        if (now - safeAt < 5000L || usageClock.usedMs < interventionMs) return
        if (!CoachingAutoStart.enabled(this)) return
        showPuppy(transition = true)
    }
    private fun onReelsTransition() {
        onUserActivity("Instagram 릴스 전환")
        if (running && bedtimeSnoozeTracker.isFinalCheckInDue()) {
            if (checkBedtimeSnooze(SystemClock.elapsedRealtime(), fromTransition = true)) return
        }
        if (retryPending) { checkRetry(true); return }
        if (!running || responseController.offered || responseController.suppressed || bedtimeCareController.isDialogShowing()) return
        val now = SystemClock.elapsedRealtime()
        if (responseController.retryAt != null && now < (responseController.retryAt ?: 0L)) return
        if (nightBedtimeCarePending) {
            nightBedtimeCarePending = false
            showPuppy(transition = true, forceNightBedtimeCare = true)
            return
        }
        if (jevMode()) {
            val hasApproval = jev.hasTransferrableApproval()
            if (running && hasApproval) {
                jev.promotePendingTransfer(JevSettings.INSTAGRAM)
                showPuppy(transition = true)
            }
            if (overlay == null && !bedtimeCareController.isDialogShowing()) {
                maybeShowContextualPreIntervention(now, transition = true)
            }
            return
        }
        // Only a transition AFTER arming can trigger this path.
        if (!waitingTransition) {
            maybeShowContextualPreIntervention(now, transition = true)
            return
        }
        if (!observeUsage() || !waitingTransition) return
        val safeAt = safeSince ?: return
        if (WritingGuard.blockReason() != null) { safeSince = null; return }
        if (now - safeAt < 5000L || usageClock.usedMs < interventionMs) return
        if (ReelsProbe.screenState() != 1 || !CoachingAutoStart.enabled(this)) return
        showPuppy(transition = true)
    }
    private fun onInstagramModeTransition(event: com.example.itv.infrastructure.observation.instagram.InstagramTransitionEvent) {
        onUserActivity("Instagram 화면 전환 (${event.eventType})")
        if (running && bedtimeSnoozeTracker.isFinalCheckInDue()) {
            if (checkBedtimeSnooze(SystemClock.elapsedRealtime(), fromTransition = true)) return
        }
        if (retryPending) { checkRetry(true); return }
        if (!running || responseController.offered || responseController.suppressed || bedtimeCareController.isDialogShowing()) return
        val now = SystemClock.elapsedRealtime()
        if (responseController.retryAt != null && now < (responseController.retryAt ?: 0L)) return
        if (nightBedtimeCarePending) {
            nightBedtimeCarePending = false
            showPuppy(transition = true, forceNightBedtimeCare = true)
            return
        }
        if (jevMode()) {
            val hasApproval = jev.hasTransferrableApproval()
            if (running && hasApproval) {
                jev.promotePendingTransfer(JevSettings.INSTAGRAM)
                showPuppy(transition = true)
            }
            if (overlay == null && !bedtimeCareController.isDialogShowing()) {
                maybeShowContextualPreIntervention(now, transition = true)
            }
            return
        }
        if (!waitingTransition) {
            maybeShowContextualPreIntervention(now, transition = true)
            return
        }
        if (!observeUsage() || !waitingTransition) return
        val safeAt = safeSince ?: return
        if (WritingGuard.blockReason() != null) { safeSince = null; return }
        if (now - safeAt < 5000L || usageClock.usedMs < interventionMs) return
        if (!CoachingAutoStart.enabled(this)) return
        showPuppy(transition = true)
    }
    private fun onGeneralAppEligibleTransition(event: com.example.itv.infrastructure.observation.GeneralAppTransitionEvent) {
        onUserActivity("일반/게임 앱 개입 가능 전환 (${event.appName})")
        if (running && bedtimeSnoozeTracker.isFinalCheckInDue()) {
            if (checkBedtimeSnooze(SystemClock.elapsedRealtime(), fromTransition = true)) return
        }
        if (retryPending) { checkRetry(true); return }
        if (!running || responseController.offered || responseController.suppressed || bedtimeCareController.isDialogShowing()) return
        val now = SystemClock.elapsedRealtime()
        if (responseController.retryAt != null && now < (responseController.retryAt ?: 0L)) return
        if (nightBedtimeCarePending) {
            nightBedtimeCarePending = false
            showPuppy(transition = true, forceNightBedtimeCare = true)
            return
        }
        if (jevMode()) {
            val hasApproval = jev.hasTransferrableApproval()
            if (running && hasApproval) {
                jev.promotePendingTransfer(event.packageName)
                showPuppy(transition = true)
            }
            if (overlay == null && !bedtimeCareController.isDialogShowing()) {
                maybeShowContextualPreIntervention(now, transition = true)
            }
            return
        }
        if (!waitingTransition) {
            maybeShowContextualPreIntervention(now, transition = true)
            return
        }
        if (!observeUsage() || !waitingTransition) return
        val safeAt = safeSince ?: return
        if (WritingGuard.blockReason() != null) { safeSince = null; return }
        if (now - safeAt < 5000L || usageClock.usedMs < interventionMs) return
        if (!CoachingAutoStart.enabled(this)) return
        showPuppy(transition = true)
    }
    private fun showPuppy(transition: Boolean = true, forceNightBedtimeCare: Boolean = false) {
        // 0. 취침 케어 또는 이전 개입에서 닫기/완료(suppressed), '나중에' 유예시간(retryAt) 대기, 통화 중, 또는 취침 케어가 표시 중이면 무조건 차단 (Jev/일반 모드 공통)
        if (responseController.suppressed) return
        val now = SystemClock.elapsedRealtime()
        if (responseController.retryAt != null && now < (responseController.retryAt ?: 0L)) return
        if (bedtimeCareController.isDialogShowing()) return
        if (isInActivePhoneOrVoipCall()) return

        val isJev = jevMode()
        // 1. 메시지·문서·키보드 입력·인스타 DM·금융/뱅킹 앱 중 개입 절대 금지
        if (WritingGuard.blockReason() != null || observer.snapshot().isActivelyWriting()) return
        val currentFg = JevObservationHub.foregroundPackage
        if (JevSettings.isDocumentOrMessagingPackage(currentFg) ||
            com.example.itv.infrastructure.observation.GeneralAppTracker.isFinancialPackage(currentFg)
        ) return

        // 2. 유튜브 숏폼 댓글 또는 인스타그램 댓글·스토리·DM 열람 중에는 절대 개입하지 않음
        val ytMode = com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.snapshot.value.mode
        if (currentFg == JevSettings.YOUTUBE && ytMode == com.example.itv.infrastructure.observation.youtube.YoutubeWatchMode.SHORTS_COMMENTS) {
            return
        }
        val igMode = com.example.itv.infrastructure.observation.instagram.InstagramTracker.snapshot.value.mode
        if (currentFg == JevSettings.INSTAGRAM && (
                igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.COMMENTS ||
                    igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.STORY ||
                    igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.DM
                )
        ) {
            return
        }

        // 2-1. 유튜브·인스타그램 외 모든 앱(게임, 외부 OTT 영상, 음성통화 등)에서도 HUD 판정이 개입 가능(🟢 ELIGIBLE)이 아니면 절대 개입하지 않고 대기
        if (currentFg != JevSettings.YOUTUBE &&
            currentFg != JevSettings.INSTAGRAM &&
            com.example.itv.infrastructure.observation.GeneralAppTracker.isInterventionDeferredOrBlocked(currentFg)
        ) {
            return
        }

        // 3. 숏폼(쇼츠·릴스) 및 롱폼 영상 시청 중에는 비전환(transition == false) 타이머 틱에서 절대 중간 개입 금지
        if (!transition) {
            val isWatchingShortform = YoutubeProbe.screenState() == 1 ||
                ReelsProbe.screenState() == 1 ||
                com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyInShortsOrComments() ||
                com.example.itv.infrastructure.observation.instagram.InstagramTracker.isActivelyInReelsCommentsOrStory()
            val isWatchingLongform = com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyWatchingLongform()
            if (isWatchingShortform || isWatchingLongform) return
        }

        val ambient = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).snapshot.value
        val coachingSettings = com.example.itv.infrastructure.coaching.UserCoachingSettingsStore.getInstance(this).loadSettings()
        val isTest = testMode()
        val nightBudgetMs = if (isTest) 30_000L else 30 * 60 * 1000L
        val currentContinuousMs = if (isJev) {
            jev.sessionState("ALL")?.continuousMs ?: jev.state.value.context?.continuousMs ?: usageClock.usedMs
        } else {
            usageClock.usedMs
        }
        val effectiveBedtimeDist = ambient.effectiveBedtimeDistanceMinutes
        val isPreBedtime = effectiveBedtimeDist != null && effectiveBedtimeDist < 0
        val isLongUsageBeforeBed = currentContinuousMs >= nightBudgetMs

        // 취침 개입(3분기 케어) 조건:
        // 1) ambient.isBedtimeCandidate && coachingSettings.bedtimeCareEnabled
        // 2) 기준 취침 시각(권장 우선, 추정 폴백) 전 1시간 이내(isPreBedtime)라면 어두운 방에서 30분(테스트 30초) 이상 연속 사용했을 때만 취침 케어로 전환
        //    (취침 전 연속 사용 시간이 부족하다면 일반 강아지 코칭으로 진행)
        val shouldTriggerBedtimeCare = ambient.isBedtimeCandidate &&
            !ambient.isBedtimeCareSkippedTonight &&
            coachingSettings.bedtimeCareEnabled &&
            (!isPreBedtime || isLongUsageBeforeBed)
        val bypassJevGateForNightBudget = forceNightBedtimeCare && shouldTriggerBedtimeCare

        var jevApprovedForShow = false
        if (isJev) {
            jev.promotePendingTransfer(currentFg)
            jevApprovedForShow = jev.canShow(transition)
            if (!jevApprovedForShow && !bypassJevGateForNightBudget) return
        }
        else if (!bypassJevGateForNightBudget) {
            if (usageClock.usedMs < interventionMs) return
            val safeAt = safeSince ?: return
            if (SystemClock.elapsedRealtime() - safeAt < 5000L) return
        }
        val notificationOnly = isNotificationOnlyActive()
        if (completionView != null || missionController.state.id != null || overlay != null || activeNotificationOfferId != null || !unlocked() || !com.example.itv.composition.CoachingAccess.ready(this)) return
        if (!notificationOnly && !Settings.canDrawOverlays(this)) return

        // 가로 모드(전체화면 영상·게임 등)에서는 자동 개입을 보류하고 세로 모드 전환 시 재평가·표시합니다.
        if (isLandscapeNow()) {
            landscapeDeferred = true
            if (shouldTriggerBedtimeCare || forceNightBedtimeCare) {
                nightBedtimeCarePending = true
            }
            if (!isJev) {
                waitingTransition = true
            }
            return
        }
        landscapeDeferred = false

        val jevOfferId = if (isJev && jevApprovedForShow) jev.approvedId() else null
        val responseMs = TestCoachingPolicy.responseMs(isJev)
        val shortformApp = when {
            YoutubeProbe.screenState() == 1 ||
                (currentFg == JevSettings.YOUTUBE && com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.isActivelyInShortsOrComments()) -> "YouTube 쇼츠"
            ReelsProbe.screenState() == 1 ||
                (currentFg == JevSettings.INSTAGRAM && igMode == com.example.itv.infrastructure.observation.instagram.InstagramScreenMode.REELS) -> "Instagram 릴스"
            else -> null
        }

        if (shouldTriggerBedtimeCare) {
            val darkStatus = com.example.itv.infrastructure.observation.LightAndBrightnessTracker
                .getInstance(this)
                .evaluateEffectiveDarkRoom(nowElapsedMs = now, isTestMode = isTest)
            val isPastBedtime = !isPreBedtime || ambient.bedtimePhase == com.example.itv.infrastructure.observation.BedtimePhase.PAST_BEDTIME
            if (com.example.itv.domain.coaching.ContextualPreInterventionPolicy.shouldPrecedeBedtimeCare(
                    isPastBedtime = isPastBedtime,
                    ambientLux = darkStatus.lux,
                    isOccluded = darkStatus.isOccluded,
                    alreadyTriggeredInSession = preInterventionTriggeredInSession
                )
            ) {
                // 취침 시간 진입·경과 시 전면 취침 케어 전에 약한 개입(GENTLE)을 사전 개입으로 먼저 보여줍니다.
                val passedMin = effectiveBedtimeDist?.takeIf { it >= 0 }
                    ?: jev.state.value.context?.bedtimePassedMinutes?.takeIf { it >= 0 }
                showGentlePreIntervention(
                    decision = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.bedtimeCarePrecedingDecision(
                        bedtimePassedMinutes = passedMin,
                        isDarkRoom = darkStatus.isDark,
                        recommendedRangeMinutes = if (ambient.isUsingRecommendedBedtime) ambient.recommendedBedtimeRangeMinutes else null,
                        recommendedWindowLabel = if (ambient.isUsingRecommendedBedtime) ambient.recommendedBedtimeWindowLabel else null
                    ),
                    transition = transition
                )
                return
            }
            val graceMs = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.graceWindowMs(isTest)
            if (preInterventionTriggeredInSession &&
                preInterventionShownAtElapsed > 0L &&
                (now - preInterventionShownAtElapsed) < graceMs
            ) {
                // 사전 개입 직후 짧은 유예 시간 동안에는 사용자가 스스로 멈출 수 있도록 전면 취침 케어를 잠시 대기합니다.
                return
            }
            removeOverlay()
            responseController.offered = true
            val offerId = jevOfferId ?: java.util.UUID.randomUUID().toString().take(8)
            responseController.offerId = offerId
            if (isJev && jevApprovedForShow) jev.shown()
            InterventionJournal.add(this, offerId, "취침 케어 개입 표시 (3분기)")
            val ctx = if (isJev) jev.state.value.context else null
            val continuousMin = (ctx?.continuousMs ?: usageClock.usedMs) / 60000.0
            val recRange = ambient.recommendedBedtimeRangeMinutes
            val bedtimePassedMin = if (ambient.isUsingRecommendedBedtime && effectiveBedtimeDist != null && effectiveBedtimeDist >= 0) {
                if (effectiveBedtimeDist < recRange) 0 else (effectiveBedtimeDist - recRange)
            } else {
                ctx?.bedtimePassedMinutes ?: effectiveBedtimeDist?.takeIf { it > 0 }
            }
            val jevProb = if (isJev) jev.state.value.probability else null
            val baseThreshold = jev.store.settings.value.probabilityThreshold
            val effThreshold = if (ctx != null) com.example.itv.domain.jev.JevCandidatePolicy.effectiveThreshold(jev.store.settings.value, ctx) else baseThreshold
            val probDiff = if (jevProb != null) (jevProb - effThreshold).coerceAtLeast(0.0) else null

            nightBedtimeCarePending = false
            deferredImmersionBannerTracker.resetWaitingEpisode()
            if (com.example.itv.presentation.coaching.LongformDiagnosticHud.isShowing) {
                com.example.itv.presentation.coaching.LongformDiagnosticHud.setSleepingState(false)
            }
            if (com.example.itv.presentation.coaching.MiniMungOverlay.isShowing) {
                com.example.itv.presentation.coaching.MiniMungOverlay.setSleepingState(false)
            }

            if (notificationOnly) {
                val missionContext = buildMissionSelectionContext(ambient, ambient.posture, shortformApp)
                val rec = com.example.itv.domain.coaching.RestMissionCatalog.pick(ambient.posture, false, missionContext)
                currentRecommendation = rec
                offerFromJev = isJev
                notificationOfferIsBedtimeCare = true
                notificationBedtimeJevApproved = jevApprovedForShow
                responseController.deadline = SystemClock.elapsedRealtime() + 60_000L
                val winLabel = ambient.recommendedBedtimeWindowLabel?.let { "($it)" } ?: ""
                val bedtimeLead = when {
                    ambient.isUsingRecommendedBedtime && effectiveBedtimeDist != null && effectiveBedtimeDist in 0 until recRange -> {
                        val remainToEnd = (recRange - effectiveBedtimeDist).coerceAtLeast(1)
                        "지금이 권장 취침 시간${winLabel}이에요(마감 ${remainToEnd}분 전)."
                    }
                    ambient.isUsingRecommendedBedtime && effectiveBedtimeDist != null && effectiveBedtimeDist >= recRange -> {
                        val pastEnd = effectiveBedtimeDist - recRange
                        if (pastEnd > 0) {
                            "권장 취침${winLabel} 마감 후 ${pastEnd}분 지났어요."
                        } else {
                            "권장 취침${winLabel} 마감 시각이에요."
                        }
                    }
                    bedtimePassedMin != null && bedtimePassedMin > 0 ->
                        "평소 취침 시간보다 ${bedtimePassedMin}분 지났어요."
                    else ->
                        "늦은 시간까지 화면을 보고 있어요."
                }
                val bedtimeBody = "$bedtimeLead 눌러서 취침 케어(생각 비우기 · 수면 ASMR · 10분 미루기)를 선택해 보세요."
                postNotificationCoachingOffer(
                    offerId = offerId,
                    reasons = listOf("야간 취침 케어 권장"),
                    recommendation = rec,
                    tone = coachingSettings.tone,
                    intensity = CharacterIntensity.NORMAL,
                    isBedtimeCare = true,
                    bedtimePassedMinutes = bedtimePassedMin,
                    continuousMinutes = continuousMin,
                    jevProbabilityDiff = probDiff,
                    customTitleOverride = "🌙 취침할 시간이에요",
                    customBodyOverride = bedtimeBody,
                    requiredRestSeconds = TestCoachingPolicy.calculateRestMs(isJev, usageClock.usedMs) / 1000L,
                )
                handler.removeCallbacks(offerTimeout)
                handler.postDelayed(offerTimeout, 60_000L)
                com.example.itv.composition.CoachingAccess.state(this, "취침 케어 알림 전송 · 눌러서 취침 3분기 케어 선택 대기")
                return
            }

            bedtimeCareController.showBedtimeCareDialog(
                containerHost = null,
                bedtimePassedMinutes = bedtimePassedMin,
                continuousMinutes = continuousMin,
                jevProbabilityDiff = probDiff,
                onOutcome = { outcome ->
                    applyBedtimeCareOutcome(
                        offerId = offerId,
                        outcome = outcome,
                        isJevOffer = isJev,
                        jevApproved = jevApprovedForShow
                    )
                }
            )
            return
        }
        val reasons = com.example.itv.domain.coaching.InterventionReasonResolver.resolveReasons(
            isJev = isJev,
            jevContext = if (isJev) jev.state.value.context else null,
            continuousUsedMs = usageClock.usedMs,
            ambient = ambient,
            shortformAppName = shortformApp,
            categoryDurationsMs = com.example.itv.infrastructure.observation.SessionCategoryTracker.getCategoryDurationsSnapshot()
        )
        val effectiveIntensity = getEffectiveIntensity()
        lastOfferedIntensity = effectiveIntensity
        val isStrong = effectiveIntensity == CharacterIntensity.STRONG
        val showLateWake = shouldShowLateWakeOption(ambient)
        val rec = prepareDurationOptions(ambient, ambient.posture, isStrong = isStrong, shortformAppName = shortformApp)
        if (notificationOnly) {
            val offerId = jevOfferId ?: java.util.UUID.randomUUID().toString().take(8)
            val notifyResponseMs = maxOf(responseMs, 45_000L)
            offerFromJev = isJev
            offerIsPreIntervention = false
            displayedPackage = JevObservationHub.foregroundPackage.takeIf { SystemClock.elapsedRealtime() - JevObservationHub.checkedAt in 0..4000 }
            responseController.offered = true
            waitingTransition = false
            waitingYoutube = false
            deferredImmersionBannerTracker.resetWaitingEpisode()
            responseController.retryAt = null
            responseController.offerId = offerId
            journal.engine = if (isJev) "JEV" else "RULE"
            journal.policyVersion = if (isJev) "jev-candidate-v1" else "test-coaching-v2"
            journal.onStructured = if (isJev && jevOfferId != null) { _, kind ->
                if (kind in setOf("MISSION_REQUESTED", "START_NOT_OBSERVED", "REST_STARTED", "REST_COMPLETED", "INTERRUPTED"))
                    jev.recordMission(jevOfferId, kind)
            } else null
            journal.structured(offerId, "OFFER_SHOWN")
            if (isJev) jev.shown()
            responseController.deadline = SystemClock.elapsedRealtime() + notifyResponseMs
            InterventionJournal.add(this, offerId, "알림 코칭 전송 (알림만 받기)")
            postNotificationCoachingOffer(
                offerId = offerId,
                reasons = reasons,
                recommendation = rec,
                tone = coachingSettings.tone,
                intensity = effectiveIntensity,
                showLateWakeOption = showLateWake,
                requiredRestSeconds = selectedDurationOption.durationSeconds(testMode()),
                defaultDurationOption = selectedDurationOption,
                durationRecommendations = currentDurationOptions,
                useTestModeDurations = testMode(),
            )
            handler.removeCallbacks(offerTimeout)
            handler.postDelayed(offerTimeout, notifyResponseMs)
            com.example.itv.composition.CoachingAccess.state(this, "알림 코칭 전송됨 · 알림 탭 시 선택지 표시")
            return
        }
        val (root, params) = overlayFactory.offer(
            ::onChoice,
            reasons,
            intensityOverride = effectiveIntensity,
            recommendation = rec,
            showLateWakeOption = showLateWake
        )
        try {
            wm.addView(root, params); overlay = root; offerFromJev = isJev
            displayedPackage = JevObservationHub.foregroundPackage.takeIf { SystemClock.elapsedRealtime() - JevObservationHub.checkedAt in 0..4000 }
            responseController.offered = true; waitingTransition = false; waitingYoutube = false; deferredImmersionBannerTracker.resetWaitingEpisode(); responseController.retryAt = null
            responseController.offerId = jevOfferId ?: java.util.UUID.randomUUID().toString().take(8)
            journal.engine=if(isJev)"JEV" else "RULE"
            journal.policyVersion=if(isJev)"jev-candidate-v1" else "test-coaching-v2"
            journal.onStructured=if(isJev && jevOfferId!=null) { _,kind ->
                if(kind in setOf("MISSION_REQUESTED","START_NOT_OBSERVED","REST_STARTED","REST_COMPLETED","INTERRUPTED"))
                    jev.recordMission(jevOfferId,kind)
            } else null
            journal.structured(responseController.offerId!!,"OFFER_SHOWN")
            if (isJev) jev.shown()
            responseController.deadline = SystemClock.elapsedRealtime() + 7400L + responseMs
            InterventionJournal.add(this, responseController.offerId!!, "개입 표시 성공 · " + when {
                YoutubeProbe.screenState() == 1 -> "쇼츠"
                ReelsProbe.screenState() == 1 -> "릴스"
                currentFg == JevSettings.YOUTUBE -> "YouTube 롱폼/전환"
                else -> "일반 화면"
            })
            handler.removeCallbacks(offerTimeout); handler.postDelayed(offerTimeout, 7400L + responseMs)
            overlayFactory.attachControls(
                root = root,
                onReady = {
                    if (overlay === root && responseController.offerId != null) {
                        resetOfferTimeout("등장 애니메이션 완료")
                    }
                },
                onInteraction = { isInteracting ->
                    onPuppyInteractionStateChanged(isInteracting)
                }
            )
            if (isStrong || rec.isFacedownRequired) {
                val tracker = com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this)
                tracker.onFacedownDetectedWhileScreenOn = {
                    handler.post {
                        if (overlay === root) {
                            val offerId = responseController.offerId ?: java.util.UUID.randomUUID().toString().take(8)
                            startRestMission(offerId)
                            removeOverlay()
                            missionController.refreshStartDeadline(SystemClock.elapsedRealtime(), missionFromJev)
                        }
                        val locked = com.example.itv.infrastructure.observation.accessibility.WritingGuardService.lockScreen()
                        if (!locked) {
                            android.widget.Toast.makeText(
                            applicationContext,
                            com.example.itv.presentation.components.ItvFeedbackCopy.FACEDOWN_DETECTED_LOCK_FALLBACK,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        }
                    }
                }
                tracker.startFacedownMonitoring()
            }
            com.example.itv.composition.CoachingAccess.state(this, "강아지 제안 표시됨 · 선택 대기")
            val activeOfferId = responseController.offerId ?: java.util.UUID.randomUUID().toString().take(8)
            CoachingNotificationOfferBus.publish(
                PendingNotificationOffer(
                    offerId = activeOfferId,
                    title = "강아지 친구가 쉬어가자고 해요",
                    message = reasons.firstOrNull() ?: "화면을 계속 사용하고 있어요. 잠깐 쉬어갈까요?",
                    reasons = reasons,
                    recommendation = rec,
                    tone = coachingSettings.tone,
                    intensity = effectiveIntensity,
                    showLateWakeOption = showLateWake,
                    requiredRestSeconds = selectedDurationOption.durationSeconds(testMode()),
                    defaultDurationOption = selectedDurationOption,
                    durationRecommendations = currentDurationOptions,
                    useTestModeDurations = testMode(),
                    createdAtElapsedMs = SystemClock.elapsedRealtime(),
                )
            )
            val open = createOpenCoachingChoicePendingIntent()
            try { nm.notify(7102, Notification.Builder(this, com.example.itv.composition.CoachingAccess.ALERT)
                .setSmallIcon(R.drawable.ic_coaching_notification)
                .setContentTitle("강아지 친구가 쉬어가자고 해요")
                .setContentText("탭해서 휴식하기·나중에·계속하기를 선택하세요")
                .setContentIntent(open).setAutoCancel(true).build())
            } catch (_: Exception) {
                InterventionJournal.add(this, responseController.offerId ?: "-", "제안 알림 전송 실패 · 오버레이는 표시됨")
            }
        } catch (_: Exception) {
            if (isJev) jev.displayFailed()
            InterventionJournal.add(this, responseController.offerId ?: "-", "개입 표시 실패")
            removeOverlay(); clearNotificationOffer(); responseController.offered = true
            com.example.itv.composition.CoachingAccess.state(this, "표시 실패 · 앱 보안 설정/오버레이 권한 확인 후 감시를 다시 시작하세요")
        }
    }
    private fun detachOverlayViewsForNotificationChoice() {
        cancelRetryOfferTimeout()
        puppyInteracting = false
        reactionInProgress = false
        val previousOverlay = overlay
        overlay = null
        displayedPackage = null
        previousOverlay?.let {
            overlayFactory.removeControls(it)
            try { wm.removeView(it) } catch (_: Exception) {}
        }
    }

    private fun removeOverlay(preserveForAppSwitch: Boolean = false) {
        val wasPreOrKnock = offerIsPreIntervention || offerIsFriendKnock
        if (overlay != null && JevFeature.available() && offerFromJev && !wasPreOrKnock) {
            if (!preserveForAppSwitch) {
                jev.cancelled(closingCause)
            }
        }
        if (responseController.offerId != null) {
            if (!preserveForAppSwitch && !wasPreOrKnock) {
                finishOffer(closingCause)
            } else {
                handler.removeCallbacks(offerTimeout)
                responseController.offerId = null
                responseController.deadline = 0L
                responseController.offered = false
            }
        }
        // Clear the reference before detach callbacks to avoid reentrant removal.
        cancelRetryOfferTimeout()
        puppyInteracting = false
        val previousOverlay = overlay
        overlay = null;displayedPackage=null;retryVisible=false;reactionInProgress=false;isRestMissionFailure=false;offerIsPreIntervention=false;offerIsFriendKnock=false;activeFriendKnockSenderName=null;offerFromJev=false
        previousOverlay?.let { overlayFactory.removeControls(it); try { wm.removeView(it) } catch (_: Exception) {} }
        if (!notificationChoiceSheetOpen && (previousOverlay != null || preserveForAppSwitch)) {
            clearNotificationOffer()
        }
        if (missionController.state.id == null) {
            com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).stopFacedownMonitoring()
        }
    }

    private var activeNotificationOfferId: String? = null
    private var notificationOfferIsBedtimeCare: Boolean = false
    private var notificationBedtimeJevApproved: Boolean = false
    private var notificationChoiceSheetOpen: Boolean = false

    private fun isNotificationOnlyActive(): Boolean =
        com.example.itv.composition.CoachingAccess.isNotificationOnly(this)

    private fun createOpenCoachingChoicePendingIntent(): PendingIntent {
        val intent = Intent(this, com.example.itv.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(com.example.itv.MainActivity.EXTRA_OPEN_COACHING_CHOICE, true)
        }
        return PendingIntent.getActivity(
            this,
            7102,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun postNotificationCoachingOffer(
        offerId: String,
        reasons: List<String>,
        recommendation: com.example.itv.domain.coaching.RestRecommendation,
        tone: com.example.itv.domain.coaching.CoachingTone,
        intensity: CharacterIntensity,
        isRetry: Boolean = false,
        isPreIntervention: Boolean = false,
        isBedtimeCare: Boolean = false,
        showLateWakeOption: Boolean = false,
        bedtimePassedMinutes: Int? = null,
        continuousMinutes: Double? = null,
        jevProbabilityDiff: Double? = null,
        remainingRestSeconds: Long? = null,
        prepareSeconds: Long = 10L,
        requiredRestSeconds: Long = 30L,
        defaultDurationOption: com.example.itv.domain.coaching.RestDurationOption = com.example.itv.domain.coaching.RestDurationOption.QUICK_30S,
        durationRecommendations: Map<com.example.itv.domain.coaching.RestDurationOption, com.example.itv.domain.coaching.RestRecommendation> = emptyMap(),
        useTestModeDurations: Boolean = false,
        customTitleOverride: String? = null,
        customBodyOverride: String? = null,
    ) {
        val situation = when {
            isRetry -> com.example.itv.domain.coaching.SpeechSituation.RETRY_INCOMPLETE
            isPreIntervention -> com.example.itv.domain.coaching.SpeechSituation.GENTLE_OFFER
            intensity == CharacterIntensity.STRONG -> com.example.itv.domain.coaching.SpeechSituation.STRONG_OFFER
            else -> com.example.itv.domain.coaching.SpeechSituation.NORMAL_OFFER_TITLE
        }
        val primaryReason = reasons.firstOrNull()
        val speech = com.example.itv.domain.coaching.CoachingSpeechCatalog.pickSpeech(
            situation = situation,
            tone = tone,
            reason = primaryReason,
        )
        val title = customTitleOverride ?: when {
            isRetry -> "🐾 휴식 시간이 아직 남아 있어요"
            isPreIntervention -> "🌿 잠깐 쉬어가 볼까요?"
            else -> "🐾 $speech"
        }
        val body = customBodyOverride ?: buildString {
            if (!primaryReason.isNullOrBlank()) {
                append(primaryReason)
                append('\n')
            }
            append("추천 미션: ")
            append(recommendation.title)
            append(" · 눌러서 휴식하기 / 나중에 / 계속하기 선택")
        }

        val pendingOffer = PendingNotificationOffer(
            offerId = offerId,
            title = title,
            message = customBodyOverride ?: primaryReason ?: speech,
            reasons = reasons,
            recommendation = recommendation,
            tone = tone,
            intensity = intensity,
            isRetry = isRetry,
            isPreIntervention = isPreIntervention,
            isBedtimeCare = isBedtimeCare,
            showLateWakeOption = showLateWakeOption,
            bedtimePassedMinutes = bedtimePassedMinutes,
            continuousMinutes = continuousMinutes,
            jevProbabilityDiff = jevProbabilityDiff,
            remainingRestSeconds = remainingRestSeconds,
            prepareSeconds = prepareSeconds,
            requiredRestSeconds = requiredRestSeconds,
            defaultDurationOption = defaultDurationOption,
            durationRecommendations = durationRecommendations,
            useTestModeDurations = useTestModeDurations,
            createdAtElapsedMs = SystemClock.elapsedRealtime(),
        )
        activeNotificationOfferId = offerId
        notificationOfferIsBedtimeCare = isBedtimeCare
        CoachingNotificationOfferBus.publish(pendingOffer)

        val open = createOpenCoachingChoicePendingIntent()
        val dismissIntent = PendingIntent.getService(
            this,
            7104,
            Intent(this, CoachingMonitorService::class.java).apply {
                action = ACTION_NOTIFICATION_DISMISSED
                putExtra(EXTRA_OFFER_ID, offerId)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        try {
            val builder = Notification.Builder(this, com.example.itv.composition.CoachingAccess.ALERT)
                .setSmallIcon(R.drawable.ic_coaching_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setDeleteIntent(dismissIntent)
                .setAutoCancel(true)
            nm.notify(7102, builder.build())
        } catch (_: Exception) {
            InterventionJournal.add(this, offerId, "알림 코칭 전송 실패 · 알림 권한을 확인하세요")
        }
    }

    private fun onNotificationOfferDismissed(offerId: String?) {
        if (notificationChoiceSheetOpen || overlay != null) return
        val currentId = activeNotificationOfferId ?: return
        if (offerId != null && offerId != currentId) return
        handler.removeCallbacks(offerTimeout)
        offerTimeout.run()
    }

    private fun clearNotificationOffer(cancelSystemNotification: Boolean = true) {
        activeNotificationOfferId = null
        notificationOfferIsBedtimeCare = false
        notificationBedtimeJevApproved = false
        notificationChoiceSheetOpen = false
        CoachingNotificationOfferBus.clear()
        if (cancelSystemNotification) {
            try { nm.cancel(7102) } catch (_: Exception) {}
        }
    }

    private fun postMissionCompleteNotification(grant: com.example.itv.domain.reward.RewardGrantResult) {
        val text = if (grant.dailyCapReached) {
            "푹 쉬어줘서 고마워요! 오늘 휴식 보너스(${grant.dailyRewardCap}회)는 모두 챙겼어요 🐾"
        } else {
            val levelSuffix = if (grant.didLevelUp) " · 🎉 Lv.${grant.newLevel} 레벨업!" else ""
            "잘 쉬었어요! +${grant.expGained} EXP · +${grant.pointsGained}P 적립$levelSuffix"
        }
        val openApp = PendingIntent.getActivity(
            this,
            7103,
            Intent(this, com.example.itv.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        try {
            nm.notify(
                7103,
                Notification.Builder(this, com.example.itv.composition.CoachingAccess.ALERT)
                    .setSmallIcon(R.drawable.ic_coaching_notification)
                    .setContentTitle("🐾 휴식 미션 성공!")
                    .setContentText(text)
                    .setStyle(Notification.BigTextStyle().bigText(text))
                    .setContentIntent(openApp)
                    .setAutoCancel(true)
                    .build()
            )
        } catch (_: Exception) {}
    }

    private fun onNotificationChoiceSheetOpened() {
        if (activeNotificationOfferId == null && responseController.offerId == null && !retryVisible) return
        notificationChoiceSheetOpen = true
        if (activeNotificationOfferId == null) {
            activeNotificationOfferId = responseController.offerId ?: CoachingNotificationOfferBus.pendingOffer.value?.offerId
        }
        if (overlay != null) {
            detachOverlayViewsForNotificationChoice()
        }
        handler.removeCallbacks(offerTimeout)
        if (notificationOfferIsBedtimeCare) {
            // 취침 3분기 케어(메모 작성 / ASMR 선택 등)는 사용자가 앱 안에서 직접 완료·닫기할 때까지 시간초과로 강제 만료시키지 않습니다.
            responseController.deadline = 0L
            return
        }
        val extendedMs = 60_000L
        responseController.deadline = maxOf(responseController.deadline, SystemClock.elapsedRealtime() + extendedMs)
        handler.postDelayed(offerTimeout, extendedMs)
    }

    private fun applyBedtimeCareOutcome(
        offerId: String,
        outcome: com.example.itv.domain.sleep.BedtimeChoiceOutcome,
        isJevOffer: Boolean,
        jevApproved: Boolean,
    ) {
        responseController.offered = false
        responseController.offerId = null
        markSessionSuppressed()
        responseController.retryAt = null
        nightBedtimeCarePending = false
        if (com.example.itv.presentation.coaching.LongformDiagnosticHud.isShowing) {
            com.example.itv.presentation.coaching.LongformDiagnosticHud.setSleepingState(false)
        }
        if (com.example.itv.presentation.coaching.MiniMungOverlay.isShowing) {
            com.example.itv.presentation.coaching.MiniMungOverlay.setSleepingState(false)
        }
        when (outcome) {
            com.example.itv.domain.sleep.BedtimeChoiceOutcome.SNOOZE_WARM_FILTER -> {
                bedtimeSnoozeTracker.startSnooze(
                    nowElapsedMs = SystemClock.elapsedRealtime(),
                    filterKind = com.example.itv.domain.sleep.BedtimeScreenFilterKind.WARM_BLUE_LIGHT,
                    isTestMode = testMode()
                )
                if (isJevOffer && JevFeature.available()) {
                    if (jevApproved && jev.hasActiveOffer()) jev.respond("LATER")
                    jev.suppressCurrentSession("BEDTIME_CARE")
                }
                InterventionJournal.add(this, offerId, "취침 10분 미루기 시작 (블루라이트 차단)")
                com.example.itv.composition.CoachingAccess.state(this, "취침 10분 미루기 · 블루라이트 차단 켜짐")
            }
            com.example.itv.domain.sleep.BedtimeChoiceOutcome.SNOOZE_GRAYSCALE -> {
                bedtimeSnoozeTracker.startSnooze(
                    nowElapsedMs = SystemClock.elapsedRealtime(),
                    filterKind = com.example.itv.domain.sleep.BedtimeScreenFilterKind.GRAYSCALE,
                    isTestMode = testMode()
                )
                if (isJevOffer && JevFeature.available()) {
                    if (jevApproved && jev.hasActiveOffer()) jev.respond("LATER")
                    jev.suppressCurrentSession("BEDTIME_CARE")
                }
                InterventionJournal.add(this, offerId, "취침 10분 미루기 시작 (흑백 모드)")
                com.example.itv.composition.CoachingAccess.state(this, "취침 10분 미루기 · 흑백 모드 켜짐")
            }
            com.example.itv.domain.sleep.BedtimeChoiceOutcome.LATE_WAKE_TOMORROW_DEFER -> {
                bedtimeSnoozeTracker.reset()
                if (isJevOffer && JevFeature.available()) {
                    if (jevApproved && jev.hasActiveOffer()) jev.respond("LATER")
                    jev.suppressCurrentSession("BEDTIME_CARE_LATE_WAKE")
                }
                InterventionJournal.add(this, offerId, "내일 늦게 기상 약속 · 오늘 밤 취침 개입 미루기 (일반 코칭 유지)")
                com.example.itv.composition.CoachingAccess.state(this, "내일 늦게 기상 반영 · 오늘 밤 취침 케어만 미뤘어요")
            }
            else -> {
                bedtimeSnoozeTracker.reset()
                if (isJevOffer && JevFeature.available()) {
                    if (jevApproved && jev.hasActiveOffer()) jev.respond("DISMISS")
                    jev.suppressCurrentSession("BEDTIME_CARE")
                }
                val label = when (outcome) {
                    com.example.itv.domain.sleep.BedtimeChoiceOutcome.NOTEPAD_COMPLETED -> "마음 비우기 노트 완료"
                    com.example.itv.domain.sleep.BedtimeChoiceOutcome.ASMR_SELECTED -> "수면 ASMR 선택"
                    else -> "취침 케어 닫기/완료"
                }
                InterventionJournal.add(this, offerId, "취침 케어 완료 · $label")
                com.example.itv.composition.CoachingAccess.state(this, "$label · 충분한 휴식 전까지 재제안 안 함")
            }
        }
    }

    private fun handleNotificationBedtimeCareOutcome(
        offerId: String?,
        outcome: com.example.itv.domain.sleep.BedtimeChoiceOutcome,
    ) {
        val resolvedId = offerId ?: activeNotificationOfferId ?: responseController.offerId ?: java.util.UUID.randomUUID().toString().take(8)
        val wasJev = offerFromJev
        val jevApproved = notificationBedtimeJevApproved
        handler.removeCallbacks(offerTimeout)
        clearNotificationOffer()
        applyBedtimeCareOutcome(
            offerId = resolvedId,
            outcome = outcome,
            isJevOffer = wasJev,
            jevApproved = jevApproved,
        )
    }

    private fun handleNotificationChoice(
        offerId: String?,
        choice: String,
        durationOption: com.example.itv.domain.coaching.RestDurationOption? = null,
    ) {
        notificationChoiceSheetOpen = false
        if (durationOption != null) {
            selectedDurationOption = durationOption
            currentDurationOptions[durationOption]?.let { chosenRec ->
                currentRecommendation = chosenRec
            }
        }
        if (notificationOfferIsBedtimeCare) {
            val resolvedId = offerId ?: activeNotificationOfferId ?: responseController.offerId ?: java.util.UUID.randomUUID().toString().take(8)
            val wasJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
            handler.removeCallbacks(offerTimeout)
            clearNotificationOffer()
            when (choice) {
                "쉬기" -> {
                    responseController.offered = false
                    markSessionSuppressed()
                    responseController.offerId = null
                    responseController.retryAt = null
                    nightBedtimeCarePending = false
                    if (wasJev) jev.respond("REST")
                    missionFromJev = wasJev
                    startRestMission(resolvedId, rewardEligible = true)
                    missionController.refreshStartDeadline(SystemClock.elapsedRealtime(), missionFromJev)
                    com.example.itv.composition.CoachingAccess.state(this, "취침 케어 알림 · 휴식 미션 시작")
                }
                "나중에" -> {
                    val delayMs = TestCoachingPolicy.reminderMs(wasJev)
                    responseController.offered = false
                    responseController.suppressed = false
                    responseController.offerId = null
                    responseController.retryAt = SystemClock.elapsedRealtime() + delayMs
                    escalationTracker.recordResistance()
                    if (wasJev) jev.respond("LATER")
                    com.example.itv.composition.CoachingAccess.state(this, "취침 케어 알림 · 나중에 (${reminderText(delayMs)} 뒤 재확인)")
                }
                else -> {
                    responseController.offered = false
                    markSessionSuppressed()
                    responseController.offerId = null
                    responseController.retryAt = null
                    nightBedtimeCarePending = false
                    if (wasJev) {
                        jev.respond("DISMISS")
                        jev.suppressCurrentSession("BEDTIME_CARE")
                    }
                    com.example.itv.composition.CoachingAccess.state(this, "취침 케어 알림 · $choice 선택")
                }
            }
            return
        }

        if (choice == CoachingOverlayFactory.LATE_WAKE_TOMORROW_CHOICE) {
            val resolvedId = offerId ?: activeNotificationOfferId ?: responseController.offerId ?: java.util.UUID.randomUUID().toString().take(8)
            val wasJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
            handler.removeCallbacks(offerTimeout)
            if (wasJev) jev.respond("LATER")
            offerIsPreIntervention = false
            offerIsFriendKnock = false
            responseController.offered = false
            responseController.offerId = null
            responseController.retryAt = null
            activeMissionIntensity = null
            currentRecommendation = null
            missionController.state.clear()
            clearNotificationOffer()
            InterventionJournal.add(this, resolvedId, "알림 코칭 · 내일 늦게 일어나요 선택 (취침 기준 조정 창 열림)")
            com.example.itv.composition.CoachingAccess.state(this, "오늘 밤 취침 기준 조정 중")
            return
        }

        if (responseController.offerId == null && !retryVisible && !offerIsPreIntervention && !offerIsFriendKnock) {
            clearNotificationOffer()
            return
        }
        onChoice(choice, "")
        if (activeNotificationOfferId != null) {
            clearNotificationOffer()
        }
    }
    private var puppyInteracting = false
    private var lastActivityResetElapsed = 0L
    private fun onPuppyInteractionStateChanged(isInteracting: Boolean) {
        puppyInteracting = isInteracting
        if (isInteracting) {
            handler.removeCallbacks(offerTimeout)
            cancelRetryOfferTimeout()
            if (responseController.offerId != null) {
                val isJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
                val minGraceMs = maxOf(TestCoachingPolicy.responseMs(isJev), 60_000L)
                responseController.deadline = maxOf(
                    responseController.deadline,
                    SystemClock.elapsedRealtime() + minGraceMs
                )
            }
        } else {
            val activeRoot = overlay
            if (activeRoot != null && !reactionInProgress && !offerIsPreIntervention && !offerIsFriendKnock) {
                if (retryVisible) {
                    scheduleRetryOfferTimeout(activeRoot)
                } else if (responseController.offerId != null) {
                    resetOfferTimeout("강아지 조작 종료")
                }
            }
        }
    }
    fun onUserActivity(reason: String) {
        val activeRoot = overlay ?: return
        if (reactionInProgress || offerIsPreIntervention || offerIsFriendKnock) return
        if (puppyInteracting) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastActivityResetElapsed < 3_000L) return
        lastActivityResetElapsed = now
        if (retryVisible) {
            scheduleRetryOfferTimeout(activeRoot)
            return
        }
        if (responseController.offerId == null) return
        // 스크롤/클릭 등 빈번한 접근성 이벤트는 저널 스팸 없이 타이머만 조용히 연장
        val logReason = if (reason.startsWith("accessibility_")) "" else reason
        resetOfferTimeout(logReason)
    }
    private fun resetOfferTimeout(reason: String = "") {
        if (overlay == null || reactionInProgress || offerIsPreIntervention || offerIsFriendKnock || responseController.offerId == null) return
        val isJev = offerFromJev && JevFeature.available() && jev.hasActiveOffer()
        val responseMs = TestCoachingPolicy.responseMs(isJev)
        responseController.deadline = SystemClock.elapsedRealtime() + responseMs
        handler.removeCallbacks(offerTimeout)
        handler.postDelayed(offerTimeout, responseMs)
        if (reason.isNotEmpty() && responseController.offerId != null) {
            InterventionJournal.add(this, responseController.offerId ?: "-", "무응답 타이머 연장 · $reason")
        }
    }
    override fun onDestroy() {
        if (instanceRef?.get() === this) instanceRef = null
        closingCause = "표시 중단 · 서비스 종료"
        friendKnockListener?.remove()
        friendKnockListener = null
        friendKnockListenerUid = null
        pendingFriendKnock = null
        friendKnockAuthListener?.let { listener ->
            runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().removeAuthStateListener(listener) }
        }
        friendKnockAuthListener = null
        com.example.itv.infrastructure.social.FriendActivityPresenceCoordinator.resetInMemory()
        if (JevFeature.available()) jev.stop()
        jevUiScope.cancel()
        missionController.stop()
        dismissCompletion()
        ReelsProbe.onTransition = null
        YoutubeProbe.onTransition = null
        com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.onLongformTransition = null
        com.example.itv.infrastructure.observation.instagram.InstagramTracker.onInstagramTransition = null
        com.example.itv.infrastructure.observation.GeneralAppTracker.onGeneralAppEligibleTransition = null
        val grayscaleCtrl = com.example.itv.infrastructure.sleep.GrayscaleOverlayController.getInstance(this)
        grayscaleCtrl.onManualDisabledListener = null
        grayscaleCtrl.onAmbientAutoRecoveredListener = null
        bedtimeSnoozeTracker.reset()
        passiveSleepTracker.reset()
        deferredImmersionBannerTracker.resetAll()
        com.example.itv.presentation.sleep.NightGentleAlertController.dismiss()
        dismissPassiveSleepPromptIfShowing()
        bedtimeCareController.dismissCurrentDialog()
        clearPersistentRestHudState()
        clearNotificationOffer()
        YoutubeProbe.coachingObservation = false
        running = false; foregroundStarted = false; handler.removeCallbacksAndMessages(null); removeOverlay(); nm.cancel(7102); nm.cancel(7106)
        if (receiverRegistered) { unregisterReceiver(receiver); receiverRegistered = false }
        com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(this).stop()
        val status = com.example.itv.composition.CoachingAccess.status(this)
        if (!status.contains("실패") && !status.contains("해제")) com.example.itv.composition.CoachingAccess.state(this, "중지됨")
        publishDiagnostics()
        stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy()
    }
}
