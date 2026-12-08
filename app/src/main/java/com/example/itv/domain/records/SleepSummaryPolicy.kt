package com.example.itv.domain.records

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

internal object SleepSummaryPolicy {
    fun minutes(date: LocalDate, automatic: Double?, confirmations: Map<String, SleepConfirmation>): Double? {
        val value = confirmations[date.toString()] ?: return automatic
        return if (value.choice == "NOT_SLEEP") 0.0
        else if (value.startMs != null && value.endMs != null)
            (value.endMs - value.startMs) / 60000.0 else automatic
    }
    fun average(values: List<Double?>): Double? = values.filterNotNull().let {
        if (it.isEmpty()) null else it.average()
    }

    /** 성인 권장 수면 시간 범위: 7~8시간 (420~480분) */
    const val RECOMMENDED_SLEEP_MIN_MINUTES: Long = 420L
    const val RECOMMENDED_SLEEP_MAX_MINUTES: Long = 480L

    data class RecommendedBedtimeRange(
        val startHour: Int,
        val startMinute: Int,
        val endHour: Int,
        val endMinute: Int
    ) {
        val startMinuteOfDay: Int get() = startHour * 60 + startMinute
        val endMinuteOfDay: Int get() = endHour * 60 + endMinute
        fun formatRange(): String = "%02d:%02d~%02d:%02d".format(startHour, startMinute, endHour, endMinute)
    }

    /**
     * 다음날 예상 기상 시각과 성인 권장 수면량(7~8시간)을 조합하여 권장 취침 시간대(예: 22:00~23:00)를 계산합니다.
     * - 가장 앞의 시간(start): 기상 시각 - 8시간 (충분한 8시간 수면 확보 기준)
     * - 가장 뒤의 시간(end): 기상 시각 - 7시간 (최소 7시간 수면 확보 기준)
     */
    fun computeRecommendedBedtimeRange(wakeHour: Int, wakeMinute: Int): RecommendedBedtimeRange {
        val wakeMinuteOfDay = ((wakeHour * 60 + wakeMinute) % 1440 + 1440) % 1440
        val startMin = ((wakeMinuteOfDay - RECOMMENDED_SLEEP_MAX_MINUTES.toInt()) % 1440 + 1440) % 1440
        val endMin = ((wakeMinuteOfDay - RECOMMENDED_SLEEP_MIN_MINUTES.toInt()) % 1440 + 1440) % 1440
        return RecommendedBedtimeRange(
            startHour = startMin / 60,
            startMinute = startMin % 60,
            endHour = endMin / 60,
            endMinute = endMin % 60
        )
    }

    data class EstimatedBedtimeWindow(
        val validCount: Int,
        val avgStartHour: Int,
        val avgStartMinute: Int,
        val avgEndHour: Int,
        val avgEndMinute: Int,
        val avgDurationMinutes: Long,
        val recommendedBedtimeStartHour: Int = computeRecommendedBedtimeRange(avgEndHour, avgEndMinute).startHour,
        val recommendedBedtimeStartMinute: Int = computeRecommendedBedtimeRange(avgEndHour, avgEndMinute).startMinute,
        val recommendedBedtimeEndHour: Int = computeRecommendedBedtimeRange(avgEndHour, avgEndMinute).endHour,
        val recommendedBedtimeEndMinute: Int = computeRecommendedBedtimeRange(avgEndHour, avgEndMinute).endMinute
    )

    data class DayOfWeekSleepProfile(
        val wakeDayOfWeek: DayOfWeek,
        val validCount: Int,
        val avgWakeHour: Int,
        val avgWakeMinute: Int,
        val avgStartHour: Int,
        val avgStartMinute: Int,
        val recommendedBedtimeHour: Int,
        val recommendedBedtimeMinute: Int,
        val avgDurationMinutes: Long,
        val recommendedBedtimeEndHour: Int = ((recommendedBedtimeHour * 60 + recommendedBedtimeMinute + 60) % 1440) / 60,
        val recommendedBedtimeEndMinute: Int = (recommendedBedtimeHour * 60 + recommendedBedtimeMinute + 60) % 60
    )

    data class WeeklySleepProfile(
        val globalWindow: EstimatedBedtimeWindow,
        val dayProfiles: Map<DayOfWeek, DayOfWeekSleepProfile>,
        val totalValidDays: Int
    )

    data class AdaptiveBedtimeTarget(
        val targetHour: Int,
        val targetMinute: Int,
        val recommendedHour: Int,
        val recommendedMinute: Int,
        val expectedWakeHour: Int,
        val expectedWakeMinute: Int,
        val sourceDescription: String,
        val isDayOfWeekSpecific: Boolean,
        val targetWakeDayOfWeek: DayOfWeek,
        val recommendedEndHour: Int = ((recommendedHour * 60 + recommendedMinute + 60) % 1440) / 60,
        val recommendedEndMinute: Int = (recommendedHour * 60 + recommendedMinute + 60) % 60
    ) {
        val recommendedStartMinuteOfDay: Int get() = recommendedHour * 60 + recommendedMinute
        val recommendedEndMinuteOfDay: Int get() = recommendedEndHour * 60 + recommendedEndMinute
        fun formatRecommendedRange(): String = "%02d:%02d~%02d:%02d".format(
            recommendedHour, recommendedMinute, recommendedEndHour, recommendedEndMinute
        )
    }

    private fun circularAverageMinute(epochList: List<Long>, zone: ZoneId): Pair<Int, Int> {
        var sumSin = 0.0
        var sumCos = 0.0
        for (ms in epochList) {
            val localTime = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime()
            val minuteOfDay = localTime.hour * 60 + localTime.minute + (localTime.second / 60.0)
            val angle = minuteOfDay / 1440.0 * 2.0 * Math.PI
            sumSin += Math.sin(angle)
            sumCos += Math.cos(angle)
        }
        val avgAngle = (Math.atan2(sumSin, sumCos) + 2.0 * Math.PI) % (2.0 * Math.PI)
        val avgMinuteOfDay = Math.round(avgAngle / (2.0 * Math.PI) * 1440.0) % 1440L
        return (avgMinuteOfDay / 60).toInt() to (avgMinuteOfDay % 60).toInt()
    }

    private data class ValidSleepSample(
        val wakeDate: LocalDate,
        val startMs: Long,
        val endMs: Long
    )

    private const val MIN_UNAMBIGUOUS_WINNER_SCORE = 65.0
    private const val MAX_UNAMBIGUOUS_RUNNER_UP_SCORE = 35.0

    /**
     * Collects reliable sleep samples for personal baseline learning:
     * - Pass 1: user-confirmed `SLEEP` days and unconfirmed single-candidate days.
     * - Pass 2: unconfirmed multi-candidate days where one candidate is clearly the real nighttime
     *   sleep (e.g., daytime work/school gap + nighttime 7h sleep) and the runner-up is clearly not
     *   a competing sleep interval (`!ambiguity.isAmbiguous`, top1 >= 65, top2 < 35).
     */
    private fun collectValidSleepSamples(
        confirmations: Map<String, SleepConfirmation>,
        candidates: List<NightSegment>,
        zone: ZoneId
    ): List<ValidSleepSample> {
        val allDates = (confirmations.keys + candidates.map { it.wakeDate.toString() }).distinct()
        val candidatesByDate = candidates
            .filter { it.end != null && it.start < it.end }
            .groupBy { it.wakeDate }

        val confirmedAndSingle = mutableListOf<ValidSleepSample>()
        val multiCandidateDates = mutableListOf<Pair<LocalDate, List<NightSegment>>>()

        for (dateStr in allDates) {
            val conf = confirmations[dateStr]
            if (conf != null) {
                if (conf.choice == "SLEEP" && conf.startMs != null && conf.endMs != null && conf.startMs < conf.endMs) {
                    val wakeDate = try {
                        LocalDate.parse(dateStr)
                    } catch (_: Exception) {
                        Instant.ofEpochMilli(conf.endMs).atZone(zone).toLocalDate()
                    }
                    confirmedAndSingle.add(ValidSleepSample(wakeDate, conf.startMs, conf.endMs))
                }
            } else {
                val date = try { LocalDate.parse(dateStr) } catch (_: Exception) { null } ?: continue
                val dayCandidates = candidatesByDate[date].orEmpty()
                when {
                    dayCandidates.size == 1 -> {
                        val single = dayCandidates.first()
                        confirmedAndSingle.add(ValidSleepSample(date, single.start, single.end!!))
                    }
                    dayCandidates.size >= 2 -> {
                        multiCandidateDates.add(date to dayCandidates)
                    }
                }
            }
        }

        if (multiCandidateDates.isEmpty()) return confirmedAndSingle

        val prelimRef = if (confirmedAndSingle.isNotEmpty()) {
            val (avgStartH, avgStartM) = circularAverageMinute(confirmedAndSingle.map { it.startMs }, zone)
            val (avgEndH, avgEndM) = circularAverageMinute(confirmedAndSingle.map { it.endMs }, zone)
            val avgDur = confirmedAndSingle.map { (it.endMs - it.startMs) / 60_000L }.average().toLong()
            HabitualSleepReference(
                avgStartMinute = avgStartH * 60 + avgStartM,
                avgEndMinute = avgEndH * 60 + avgEndM,
                avgDurationMinutes = avgDur,
                sampleCount = confirmedAndSingle.size
            )
        } else {
            null
        }

        val allSamples = confirmedAndSingle.toMutableList()
        for ((date, dayCandidates) in multiCandidateDates) {
            val check = SleepPlausibilityPolicy.evaluateAmbiguity(
                candidates = dayCandidates,
                zone = zone,
                reference = prelimRef
            )
            if (!check.isAmbiguous && check.rankedCandidates.size >= 2) {
                val top1 = check.rankedCandidates[0]
                val top2 = check.rankedCandidates[1]
                val endMs = top1.segment.end
                if (endMs != null &&
                    top1.score >= MIN_UNAMBIGUOUS_WINNER_SCORE &&
                    top2.score < MAX_UNAMBIGUOUS_RUNNER_UP_SCORE
                ) {
                    allSamples.add(ValidSleepSample(date, top1.segment.start, endMs))
                }
            }
        }
        return allSamples
    }

    /**
     * 사용자가 직접 확인한 유효 수면 기록, 단일 후보일, 그리고 명백한 주 수면이 구분되는 다중 후보일의 기록을 모아
     * 전체 평균 취침 시각 및 수면 길이를 계산합니다.
     */
    fun estimateBedtimeWindow(
        confirmations: Map<String, SleepConfirmation>,
        candidates: List<NightSegment> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault()
    ): EstimatedBedtimeWindow? {
        val validSamples = collectValidSleepSamples(confirmations, candidates, zone)
        if (validSamples.isEmpty()) return null

        val (startH, startM) = circularAverageMinute(validSamples.map { it.startMs }, zone)
        val (endH, endM) = circularAverageMinute(validSamples.map { it.endMs }, zone)
        val avgDuration = validSamples.map { (it.endMs - it.startMs) / 60000L }.average().toLong()

        return EstimatedBedtimeWindow(
            validCount = validSamples.size,
            avgStartHour = startH,
            avgStartMinute = startM,
            avgEndHour = endH,
            avgEndMinute = endM,
            avgDurationMinutes = avgDuration
        )
    }

    /**
     * 요일별 기상 패턴(비사용 종료 시각)과 수면 기록을 분석하여
     * 각 요일별 기상 시각, 실제 취침 시각, 기상 시간 기반 권장 취침 시각 프로파일을 도출합니다.
     */
    fun estimateWeeklySleepProfile(
        confirmations: Map<String, SleepConfirmation>,
        candidates: List<NightSegment> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault()
    ): WeeklySleepProfile? {
        val validSamples = collectValidSleepSamples(confirmations, candidates, zone)
        if (validSamples.isEmpty()) return null

        val (globalStartH, globalStartM) = circularAverageMinute(validSamples.map { it.startMs }, zone)
        val (globalEndH, globalEndM) = circularAverageMinute(validSamples.map { it.endMs }, zone)
        val globalAvgDuration = validSamples.map { (it.endMs - it.startMs) / 60000L }.average().toLong()
        val globalWindow = EstimatedBedtimeWindow(
            validCount = validSamples.size,
            avgStartHour = globalStartH,
            avgStartMinute = globalStartM,
            avgEndHour = globalEndH,
            avgEndMinute = globalEndM,
            avgDurationMinutes = globalAvgDuration
        )

        val segmentsByWakeDay = mutableMapOf<DayOfWeek, MutableList<Pair<Long, Long>>>()
        for (sample in validSamples) {
            segmentsByWakeDay.getOrPut(sample.wakeDate.dayOfWeek) { mutableListOf() }
                .add(sample.startMs to sample.endMs)
        }

        val dayProfiles = mutableMapOf<DayOfWeek, DayOfWeekSleepProfile>()

        for ((dow, segs) in segmentsByWakeDay) {
            if (segs.isEmpty()) continue
            val (startH, startM) = circularAverageMinute(segs.map { it.first }, zone)
            val (endH, endM) = circularAverageMinute(segs.map { it.second }, zone)
            val avgDuration = segs.map { (it.second - it.first) / 60000L }.average().toLong()

            // 다음날 기상 시각과 성인 권장 수면량(7~8시간)을 조합하여 권장 취침 시간대 계산
            val recRange = computeRecommendedBedtimeRange(endH, endM)

            dayProfiles[dow] = DayOfWeekSleepProfile(
                wakeDayOfWeek = dow,
                validCount = segs.size,
                avgWakeHour = endH,
                avgWakeMinute = endM,
                avgStartHour = startH,
                avgStartMinute = startM,
                recommendedBedtimeHour = recRange.startHour,
                recommendedBedtimeMinute = recRange.startMinute,
                avgDurationMinutes = avgDuration,
                recommendedBedtimeEndHour = recRange.endHour,
                recommendedBedtimeEndMinute = recRange.endMinute
            )
        }

        return WeeklySleepProfile(
            globalWindow = globalWindow,
            dayProfiles = dayProfiles,
            totalValidDays = globalWindow.validCount
        )
    }

    /**
     * 현재 시점(또는 특정 시점)을 기준으로, 다가오는 기상 목표 요일을 판별합니다.
     * 정오(12:00) 이후: 오늘 밤에 잠들어 '내일 아침'에 일어나므로 today.plus(1)
     * 정오 이전(00:00~11:59): 전날 밤 늦게까지 깨어있다 '오늘 아침/낮'에 일어나므로 today
     */
    fun resolveTargetWakeDayOfWeek(now: ZonedDateTime): DayOfWeek {
        return if (now.hour >= 12) {
            now.toLocalDate().dayOfWeek.plus(1)
        } else {
            now.toLocalDate().dayOfWeek
        }
    }

    /**
     * 주간 수면 프로파일과 현재 시점을 바탕으로 최적의 동적 적응형 취침 목표 시각과
     * 성인 권장 수면량(7~8시간) 기반 권장 취침 시간대(예: 22:00~23:00)를 산출합니다.
     * 내일(또는 오늘) 기상 요일의 기록이 있으면 요일별 맞춤 패턴을 적용하고,
     * 없거나 부족하면 전체 평균으로 안전하게 fallback 합니다.
     */
    fun getAdaptiveBedtimeTarget(
        weeklyProfile: WeeklySleepProfile?,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())
    ): AdaptiveBedtimeTarget {
        val targetDow = resolveTargetWakeDayOfWeek(now)
        val dowKorean = when (targetDow) {
            DayOfWeek.MONDAY -> "월"
            DayOfWeek.TUESDAY -> "화"
            DayOfWeek.WEDNESDAY -> "수"
            DayOfWeek.THURSDAY -> "목"
            DayOfWeek.FRIDAY -> "금"
            DayOfWeek.SATURDAY -> "토"
            DayOfWeek.SUNDAY -> "일"
        }

        val dayProfile = weeklyProfile?.dayProfiles?.get(targetDow)

        // 해당 기상 요일의 기록이 1건 이상 있으면 요일별 맞춤 취침/기상 패턴 우선 적용
        if (dayProfile != null && dayProfile.validCount >= 1) {
            val wakeTimeStr = "%02d:%02d".format(dayProfile.avgWakeHour, dayProfile.avgWakeMinute)
            val recRange = computeRecommendedBedtimeRange(dayProfile.avgWakeHour, dayProfile.avgWakeMinute)
            return AdaptiveBedtimeTarget(
                targetHour = dayProfile.avgStartHour,
                targetMinute = dayProfile.avgStartMinute,
                recommendedHour = recRange.startHour,
                recommendedMinute = recRange.startMinute,
                expectedWakeHour = dayProfile.avgWakeHour,
                expectedWakeMinute = dayProfile.avgWakeMinute,
                sourceDescription = "내일(${dowKorean}) 기상 패턴(${wakeTimeStr}) 기반 추정 (${dayProfile.validCount}일 기록)",
                isDayOfWeekSpecific = true,
                targetWakeDayOfWeek = targetDow,
                recommendedEndHour = recRange.endHour,
                recommendedEndMinute = recRange.endMinute
            )
        }

        // 특정 요일 기록이 없는 경우 전체 평균으로 fallback
        if (weeklyProfile != null) {
            val global = weeklyProfile.globalWindow
            val wakeTimeStr = "%02d:%02d".format(global.avgEndHour, global.avgEndMinute)
            val recRange = computeRecommendedBedtimeRange(global.avgEndHour, global.avgEndMinute)
            return AdaptiveBedtimeTarget(
                targetHour = global.avgStartHour,
                targetMinute = global.avgStartMinute,
                recommendedHour = recRange.startHour,
                recommendedMinute = recRange.startMinute,
                expectedWakeHour = global.avgEndHour,
                expectedWakeMinute = global.avgEndMinute,
                sourceDescription = "수면 추정/확인 기록 (${wakeTimeStr} 기상, 전체 ${global.validCount}일 평균)",
                isDayOfWeekSpecific = false,
                targetWakeDayOfWeek = targetDow,
                recommendedEndHour = recRange.endHour,
                recommendedEndMinute = recRange.endMinute
            )
        }

        // 데이터가 전혀 없는 경우 기본값 (기상 07:30 -> 권장 취침 23:30~00:30)
        val defaultRange = computeRecommendedBedtimeRange(7, 30)
        return AdaptiveBedtimeTarget(
            targetHour = 23,
            targetMinute = 30,
            recommendedHour = defaultRange.startHour,
            recommendedMinute = defaultRange.startMinute,
            expectedWakeHour = 7,
            expectedWakeMinute = 30,
            sourceDescription = "기본 기준 시각 (23:30)",
            isDayOfWeekSpecific = false,
            targetWakeDayOfWeek = targetDow,
            recommendedEndHour = defaultRange.endHour,
            recommendedEndMinute = defaultRange.endMinute
        )
    }

    enum class BedtimeCountdownPhase {
        DAYTIME,
        PRE_BEDTIME,
        IN_WINDOW,
        PAST_DEADLINE
    }

    data class BedtimeCountdownState(
        val phase: BedtimeCountdownPhase,
        val headline: String,
        val subLabel: String,
        val coachMessage: String,
        val progress: Float
    )

    data class WeeklySleepRhythmSummary(
        val recordedDays: Int,
        val healthySleepDays: Int,
        val bedtimeSpreadMinutes: Int?,
        val stabilityLabel: String
    )

    private fun formatCompactHourMinute(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return when {
            h > 0 && m > 0 -> "${h}시간 ${m}분"
            h > 0 -> "${h}시간"
            else -> "${m}분"
        }
    }

    /**
     * 현재 시각과 권장 취침 구간(예: 23:30~00:30)을 비교해
     * 남은 시간 카운트다운, 진행률, 단계별 강아지 한 줄 코멘트를 산출합니다.
     */
    fun evaluateBedtimeCountdown(
        target: AdaptiveBedtimeTarget,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())
    ): BedtimeCountdownState {
        val nowMin = now.hour * 60 + now.minute
        val startMin = target.recommendedStartMinuteOfDay
        val endMin = target.recommendedEndMinuteOfDay
        val wakeMin = ((target.expectedWakeHour * 60 + target.expectedWakeMinute) % 1440 + 1440) % 1440
        val rangeWidth = (((endMin - startMin) % 1440 + 1440) % 1440).coerceAtLeast(1)

        // 권장 취침 시작 시각 기준 부호 있는 거리 (-720..+719분)
        val diffFromStart = ((nowMin - startMin + 720) % 1440 + 1440) % 1440 - 720
        val wakeStr = "%02d:%02d".format(target.expectedWakeHour, target.expectedWakeMinute)
        val startStr = "%02d:%02d".format(target.recommendedHour, target.recommendedMinute)

        return when {
            diffFromStart in 0 until rangeWidth -> {
                val remainToEnd = (rangeWidth - diffFromStart).coerceAtLeast(1)
                val windowProgress = (0.88f + 0.12f * (diffFromStart.toFloat() / rangeWidth.toFloat())).coerceIn(0.88f, 1f)
                BedtimeCountdownState(
                    phase = BedtimeCountdownPhase.IN_WINDOW,
                    headline = "지금이 권장 취침 골든타임 ✨",
                    subLabel = "마감까지 ${formatCompactHourMinute(remainToEnd)} 남음",
                    coachMessage = "지금 잠들면 내일 ${wakeStr}에 개운하게 일어날 수 있어요!",
                    progress = windowProgress
                )
            }
            diffFromStart in rangeWidth..300 -> {
                val pastEnd = (diffFromStart - rangeWidth).coerceAtLeast(0)
                val headline = if (pastEnd == 0) {
                    "권장 취침 마감 시각이에요 🌙"
                } else {
                    "권장 취침 마감 +${formatCompactHourMinute(pastEnd)}"
                }
                BedtimeCountdownState(
                    phase = BedtimeCountdownPhase.PAST_DEADLINE,
                    headline = headline,
                    subLabel = "권장 ${target.formatRecommendedRange()}",
                    coachMessage = "조금 늦어졌어요 · 지금 폰을 내려놓고 푹 쉬는 게 좋아요",
                    progress = 1f
                )
            }
            else -> {
                val minutesUntilStart = ((startMin - nowMin) % 1440 + 1440) % 1440
                val wakeToStart = (((startMin - wakeMin) % 1440 + 1440) % 1440).coerceAtLeast(60)
                val elapsedSinceWake = ((nowMin - wakeMin) % 1440 + 1440) % 1440
                val rawProgress = if (elapsedSinceWake <= wakeToStart) {
                    elapsedSinceWake.toFloat() / wakeToStart.toFloat()
                } else {
                    0.06f
                }
                val clampedProgress = rawProgress.coerceIn(0.05f, 0.87f)
                if (minutesUntilStart <= 90) {
                    BedtimeCountdownState(
                        phase = BedtimeCountdownPhase.PRE_BEDTIME,
                        headline = "취침 준비 · ${formatCompactHourMinute(minutesUntilStart)} 후 시작",
                        subLabel = "권장 ${target.formatRecommendedRange()}",
                        coachMessage = "곧 취침 시간이에요 · 화면 밝기를 줄이고 쉴 준비를 해봐요",
                        progress = clampedProgress.coerceAtLeast(0.72f)
                    )
                } else {
                    BedtimeCountdownState(
                        phase = BedtimeCountdownPhase.DAYTIME,
                        headline = "권장 취침까지 ${formatCompactHourMinute(minutesUntilStart)}",
                        subLabel = "권장 ${target.formatRecommendedRange()}",
                        coachMessage = "오늘 밤 ${startStr}쯤 천천히 하루를 마무리해 볼까요?",
                        progress = clampedProgress
                    )
                }
            }
        }
    }

    /**
     * 최근 7일(today 포함) 수면 기록을 집계해 7시간+ 꿀잠 일수와 취침 시각 규칙성(원형 RMS 편차)을 계산합니다.
     */
    fun computeWeeklySleepRhythmSummary(
        today: LocalDate,
        segments: List<NightSegment>,
        confirmations: Map<String, SleepConfirmation>,
        zone: ZoneId = ZoneId.systemDefault()
    ): WeeklySleepRhythmSummary {
        val segmentsByDate = buildMap<LocalDate, NightSegment> {
            for (seg in segments) {
                if (seg.end != null && !containsKey(seg.wakeDate)) put(seg.wakeDate, seg)
            }
        }

        var recordedDays = 0
        var healthySleepDays = 0
        val bedtimeStartMsList = mutableListOf<Long>()

        for (offset in 0L..6L) {
            val date = today.minusDays(offset)
            val conf = confirmations[date.toString()]
            if (conf != null) {
                if (conf.choice == "NOT_SLEEP") continue
                if (conf.startMs != null && conf.endMs != null && conf.endMs > conf.startMs) {
                    val durMin = (conf.endMs - conf.startMs) / 60_000L
                    recordedDays++
                    if (durMin >= RECOMMENDED_SLEEP_MIN_MINUTES) healthySleepDays++
                    bedtimeStartMsList.add(conf.startMs)
                    continue
                }
            }
            val seg = segmentsByDate[date] ?: continue
            val endMs = seg.end ?: continue
            if (endMs <= seg.start) continue
            val durMin = ((endMs - seg.start) / 60_000L)
            recordedDays++
            if (durMin >= RECOMMENDED_SLEEP_MIN_MINUTES) healthySleepDays++
            bedtimeStartMsList.add(seg.start)
        }

        val spreadMinutes: Int? = if (bedtimeStartMsList.size >= 2) {
            val (avgH, avgM) = circularAverageMinute(bedtimeStartMsList, zone)
            val avgMinOfDay = avgH * 60.0 + avgM
            var sumSq = 0.0
            for (ms in bedtimeStartMsList) {
                val lt = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime()
                val m = lt.hour * 60.0 + lt.minute
                var diff = (m - avgMinOfDay) % 1440.0
                if (diff > 720.0) diff -= 1440.0
                if (diff < -720.0) diff += 1440.0
                sumSq += diff * diff
            }
            kotlin.math.round(kotlin.math.sqrt(sumSq / bedtimeStartMsList.size)).toInt()
        } else {
            null
        }

        val stabilityLabel = when {
            spreadMinutes == null -> "기록 쌓는 중"
            spreadMinutes <= 30 -> "±${spreadMinutes}분 · 안정"
            spreadMinutes <= 60 -> "±${spreadMinutes}분 · 양호"
            else -> "±${spreadMinutes}분 · 변동 큼"
        }

        return WeeklySleepRhythmSummary(
            recordedDays = recordedDays,
            healthySleepDays = healthySleepDays,
            bedtimeSpreadMinutes = spreadMinutes,
            stabilityLabel = stabilityLabel
        )
    }
}
