package com.example.itv.infrastructure.coaching

import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.coaching.CoachingTone
import com.example.itv.domain.coaching.RestDurationOption
import com.example.itv.domain.coaching.RestRecommendation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

/**
 * Snapshot of an active notification-based coaching offer awaiting explicit user choice
 * inside the in-app choice sheet (SRS FR-08 / FR-09: tapping the OS notification NEVER
 * starts a rest mission directly; it opens the 4-choice dialog).
 */
internal data class PendingNotificationOffer(
    val offerId: String,
    val title: String,
    val message: String,
    val reasons: List<String>,
    val recommendation: RestRecommendation,
    val tone: CoachingTone,
    val intensity: CharacterIntensity,
    val isRetry: Boolean = false,
    val isPreIntervention: Boolean = false,
    val isBedtimeCare: Boolean = false,
    val showLateWakeOption: Boolean = false,
    val bedtimePassedMinutes: Int? = null,
    val continuousMinutes: Double? = null,
    val jevProbabilityDiff: Double? = null,
    val remainingRestSeconds: Long? = null,
    val prepareSeconds: Long = 10L,
    val requiredRestSeconds: Long = 30L,
    val defaultDurationOption: RestDurationOption = RestDurationOption.QUICK_30S,
    val durationRecommendations: Map<RestDurationOption, RestRecommendation> = emptyMap(),
    val useTestModeDurations: Boolean = false,
    val createdAtElapsedMs: Long = 0L,
)

/**
 * Lightweight in-process bridge between [com.example.itv.presentation.coaching.CoachingMonitorService]
 * and [com.example.itv.MainActivity] / [com.example.itv.presentation.navigation.ItvMainScreen].
 */
internal object CoachingNotificationOfferBus {
    private val _pendingOffer = MutableStateFlow<PendingNotificationOffer?>(null)
    val pendingOffer: StateFlow<PendingNotificationOffer?> = _pendingOffer.asStateFlow()

    private val _openChoiceSheetNonce = MutableStateFlow(0)
    val openChoiceSheetNonce: StateFlow<Int> = _openChoiceSheetNonce.asStateFlow()
    private val consumedOpenNonce = AtomicInteger(0)

    fun publish(offer: PendingNotificationOffer) {
        _pendingOffer.value = offer
    }

    fun clear(offerId: String? = null) {
        val current = _pendingOffer.value ?: return
        if (offerId == null || current.offerId == offerId) {
            _pendingOffer.value = null
            // Mark any already-issued open request for this cleared offer as consumed so
            // Activity recreation cannot re-open a stale expired dialog/toast.
            markOpenChoiceSheetConsumedUpTo(_openChoiceSheetNonce.value)
        }
    }

    fun requestOpenChoiceSheet() {
        _openChoiceSheetNonce.value = _openChoiceSheetNonce.value + 1
    }

    /**
     * Atomically consumes an open-sheet request once per process so recreating
     * [com.example.itv.MainActivity] never replays an already-handled notification tap.
     */
    fun consumeOpenChoiceSheetRequest(nonce: Int): Boolean {
        if (nonce <= 0) return false
        while (true) {
            val prev = consumedOpenNonce.get()
            if (nonce <= prev) return false
            if (consumedOpenNonce.compareAndSet(prev, nonce)) return true
        }
    }

    private fun markOpenChoiceSheetConsumedUpTo(nonce: Int) {
        while (true) {
            val prev = consumedOpenNonce.get()
            if (nonce <= prev) return
            if (consumedOpenNonce.compareAndSet(prev, nonce)) return
        }
    }
}
