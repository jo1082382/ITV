package com.example.itv.domain.sleep

/**
 * Screen protection mode applied when the user chooses the bedtime 3rd-option snooze.
 */
enum class BedtimeScreenFilterKind {
    WARM_BLUE_LIGHT,
    GRAYSCALE,
}

/**
 * Why the single final bedtime check-in modal was triggered.
 */
enum class BedtimeFollowUpReason {
    /** User manually disabled the blue-light/grayscale filter before the snooze promise ended. */
    EARLY_FILTER_RELEASE,

    /** User kept the filter on through the snooze window and is still awake using the phone. */
    SNOOZE_EXPIRED,
}

/**
 * Outcome reported by the initial 3-way bedtime care dialog.
 */
enum class BedtimeChoiceOutcome {
    NOTEPAD_COMPLETED,
    ASMR_SELECTED,
    SNOOZE_WARM_FILTER,
    SNOOZE_GRAYSCALE,
    LATE_WAKE_TOMORROW_DEFER,
    DISMISSED,
}

/**
 * User action inside the final bedtime check-in modal.
 */
enum class BedtimeFinalCheckInChoice {
    RE_ENABLE_GRAYSCALE,
    SLEEP_NOW,
    DISMISS_TONIGHT,
}

/**
 * Internal phase of the bedtime snooze state machine.
 */
enum class BedtimeSnoozePhase {
    IDLE,
    SNOOZING,
    EARLY_RELEASE_PENDING,
    FINAL_CHECKIN_DUE,
    FINALIZED,
}

/**
 * Action emitted by [BedtimeSnoozeTracker.evaluateTick].
 */
sealed interface BedtimeSnoozeAction {
    data object None : BedtimeSnoozeAction
    data object EscalateToGrayscaleWithBanner : BedtimeSnoozeAction
    data class TriggerFinalCheckIn(val reason: BedtimeFollowUpReason) : BedtimeSnoozeAction
}

/**
 * Pure, zero-allocation state machine controlling bedtime 3rd-choice snooze ("10분 미루기"):
 *
 * 1. Hard cap of 2 modals per night session (initial bedtime dialog + at most 1 final check-in).
 * 2. If user keeps the warm blue-light filter on for 10 min -> silently escalates to hardware
 *    grayscale + non-intrusive 2.8s banner (no modal) and grants one final 10-min grace window.
 * 3. If user manually disables the screen filter before the snooze expires -> schedules the
 *    single final check-in after a short cooldown (2 min; 10s in test mode) instead of nagging
 *    immediately or giving a free pass.
 * 4. Ambient room light recovery resets cleanly without accusing the user of early release.
 */
class BedtimeSnoozeTracker {
    var phase: BedtimeSnoozePhase = BedtimeSnoozePhase.IDLE
        private set

    var activeFilter: BedtimeScreenFilterKind? = null
        private set

    var modalsShown: Int = 0
        private set

    var dueAtElapsedMs: Long = 0L
        private set

    var finalCheckInBecameDueAtMs: Long = 0L
        private set

    var followUpReason: BedtimeFollowUpReason? = null
        private set

    private var escalatedToGrayscale: Boolean = false

    fun isActive(): Boolean =
        phase == BedtimeSnoozePhase.SNOOZING ||
            phase == BedtimeSnoozePhase.EARLY_RELEASE_PENDING ||
            phase == BedtimeSnoozePhase.FINAL_CHECKIN_DUE

    fun isFinalCheckInDue(): Boolean = phase == BedtimeSnoozePhase.FINAL_CHECKIN_DUE

    fun startSnooze(
        nowElapsedMs: Long,
        filterKind: BedtimeScreenFilterKind,
        isTestMode: Boolean,
    ) {
        phase = BedtimeSnoozePhase.SNOOZING
        activeFilter = filterKind
        modalsShown = 1
        dueAtElapsedMs = nowElapsedMs + snoozeDurationMs(isTestMode)
        finalCheckInBecameDueAtMs = 0L
        followUpReason = null
        escalatedToGrayscale = (filterKind == BedtimeScreenFilterKind.GRAYSCALE)
    }

    /**
     * Called when the user explicitly turns off grayscale/blue-light mode via notification button
     * or Android system settings.
     *
     * @return true if this transitioned an active snooze into early-release follow-up pending.
     */
    fun onManualFilterReleased(nowElapsedMs: Long, isTestMode: Boolean): Boolean {
        if (phase != BedtimeSnoozePhase.SNOOZING) return false
        if (modalsShown >= MAX_NIGHT_MODALS) {
            phase = BedtimeSnoozePhase.FINALIZED
            return false
        }
        phase = BedtimeSnoozePhase.EARLY_RELEASE_PENDING
        activeFilter = null
        followUpReason = BedtimeFollowUpReason.EARLY_FILTER_RELEASE
        dueAtElapsedMs = nowElapsedMs + earlyReleaseDelayMs(isTestMode)
        return true
    }

    /**
     * Called when ambient light becomes bright (> 40 lux) and grayscale auto-restores.
     * The user turned the room lights on, so bedtime dark-room snooze ends cleanly.
     */
    fun onAmbientLightRecovered() {
        if (phase == BedtimeSnoozePhase.SNOOZING || phase == BedtimeSnoozePhase.EARLY_RELEASE_PENDING) {
            reset()
        }
    }

    /**
     * Evaluates elapsed time in O(1) with zero allocations when idle/finalized.
     */
    fun evaluateTick(nowElapsedMs: Long, isTestMode: Boolean): BedtimeSnoozeAction {
        return when (phase) {
            BedtimeSnoozePhase.IDLE,
            BedtimeSnoozePhase.FINALIZED,
            -> BedtimeSnoozeAction.None

            BedtimeSnoozePhase.SNOOZING -> {
                if (nowElapsedMs < dueAtElapsedMs) {
                    BedtimeSnoozeAction.None
                } else if (activeFilter == BedtimeScreenFilterKind.WARM_BLUE_LIGHT && !escalatedToGrayscale) {
                    activeFilter = BedtimeScreenFilterKind.GRAYSCALE
                    escalatedToGrayscale = true
                    dueAtElapsedMs = nowElapsedMs + snoozeDurationMs(isTestMode)
                    BedtimeSnoozeAction.EscalateToGrayscaleWithBanner
                } else if (modalsShown < MAX_NIGHT_MODALS) {
                    phase = BedtimeSnoozePhase.FINAL_CHECKIN_DUE
                    followUpReason = BedtimeFollowUpReason.SNOOZE_EXPIRED
                    finalCheckInBecameDueAtMs = nowElapsedMs
                    BedtimeSnoozeAction.TriggerFinalCheckIn(BedtimeFollowUpReason.SNOOZE_EXPIRED)
                } else {
                    phase = BedtimeSnoozePhase.FINALIZED
                    BedtimeSnoozeAction.None
                }
            }

            BedtimeSnoozePhase.EARLY_RELEASE_PENDING -> {
                if (nowElapsedMs < dueAtElapsedMs) {
                    BedtimeSnoozeAction.None
                } else if (modalsShown < MAX_NIGHT_MODALS) {
                    phase = BedtimeSnoozePhase.FINAL_CHECKIN_DUE
                    val reason = followUpReason ?: BedtimeFollowUpReason.EARLY_FILTER_RELEASE
                    followUpReason = reason
                    finalCheckInBecameDueAtMs = nowElapsedMs
                    BedtimeSnoozeAction.TriggerFinalCheckIn(reason)
                } else {
                    phase = BedtimeSnoozePhase.FINALIZED
                    BedtimeSnoozeAction.None
                }
            }

            BedtimeSnoozePhase.FINAL_CHECKIN_DUE -> {
                if (modalsShown >= MAX_NIGHT_MODALS) {
                    phase = BedtimeSnoozePhase.FINALIZED
                    BedtimeSnoozeAction.None
                } else {
                    BedtimeSnoozeAction.TriggerFinalCheckIn(
                        followUpReason ?: BedtimeFollowUpReason.SNOOZE_EXPIRED
                    )
                }
            }
        }
    }

    /**
     * Marks that the single allowed final check-in modal (or notification fallback) has been shown.
     * Enforces the hard cap of [MAX_NIGHT_MODALS] per night session.
     */
    fun onFinalCheckInShown() {
        modalsShown = MAX_NIGHT_MODALS
        phase = BedtimeSnoozePhase.FINALIZED
    }

    /**
     * Resets state when the user completes natural rest / sleeps / service stops.
     */
    fun reset() {
        phase = BedtimeSnoozePhase.IDLE
        activeFilter = null
        modalsShown = 0
        dueAtElapsedMs = 0L
        finalCheckInBecameDueAtMs = 0L
        followUpReason = null
        escalatedToGrayscale = false
    }

    companion object {
        const val MAX_NIGHT_MODALS = 2
        const val SNOOZE_DURATION_MS = 10 * 60_000L
        const val EARLY_RELEASE_FOLLOWUP_DELAY_MS = 2 * 60_000L
        const val FINAL_CHECKIN_NON_DISTRACTING_GRACE_MS = 90_000L

        const val TEST_SNOOZE_DURATION_MS = 20_000L
        const val TEST_EARLY_RELEASE_FOLLOWUP_DELAY_MS = 10_000L
        const val TEST_FINAL_CHECKIN_NON_DISTRACTING_GRACE_MS = 8_000L

        fun snoozeDurationMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_SNOOZE_DURATION_MS else SNOOZE_DURATION_MS

        fun earlyReleaseDelayMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_EARLY_RELEASE_FOLLOWUP_DELAY_MS else EARLY_RELEASE_FOLLOWUP_DELAY_MS

        fun nonDistractingGraceMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_FINAL_CHECKIN_NON_DISTRACTING_GRACE_MS else FINAL_CHECKIN_NON_DISTRACTING_GRACE_MS
    }
}
