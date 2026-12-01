package com.gamss.android.feature.game.clicker

internal const val COUNTDOWN_MS = 3_000L
internal const val GAME_DURATION_MS = 30_000L
private const val TOTAL_DURATION_MS = COUNTDOWN_MS + GAME_DURATION_MS

// 30초 안에 채우려면 초당 10번꼴로 눌러야 한다.
internal const val FULL_GAUGE_TAPS = 300
internal const val CLEAR_BONUS = 100

// 남은 시간 1초당 100점이다.
private const val BONUS_PER_TENTH = 10
private const val MS_PER_TENTH = 100L
private const val MS_PER_SECOND = 1_000L

internal enum class ClickerGamePhase { Countdown, Playing, Finished }

/**
 * 3초 카운트다운 뒤 30초 동안 누른다. 게이지를 가득 채우면 그 자리에서 끝나고 [CLEAR_BONUS]와
 * 남은 시간 보너스를 더한다. 못 채우면 누른 횟수가 점수다. 단계는 누른 횟수와 흐른 시간으로만 정한다.
 */
internal data class ClickerGameState(
    val taps: Int = 0,
    val elapsedMs: Long = 0L,
) {
    val isCleared: Boolean get() = taps >= FULL_GAUGE_TAPS

    val phase: ClickerGamePhase
        get() = when {
            isCleared -> ClickerGamePhase.Finished
            elapsedMs < COUNTDOWN_MS -> ClickerGamePhase.Countdown
            elapsedMs < TOTAL_DURATION_MS -> ClickerGamePhase.Playing
            else -> ClickerGamePhase.Finished
        }

    // 끝나면 시간이 더 흐르지 않으므로 남은 시간은 채운 순간의 값이다.
    val timeBonus: Int get() = if (isCleared) remainingTenths.toInt() * BONUS_PER_TENTH else 0

    val score: Int get() = if (isCleared) taps + CLEAR_BONUS + timeBonus else taps

    val gauge: Float get() = (taps.toFloat() / FULL_GAUGE_TAPS).coerceAtMost(1f)

    val countdownSecond: Int?
        get() = if (phase == ClickerGamePhase.Countdown) {
            ((COUNTDOWN_MS - elapsedMs + MS_PER_SECOND - 1) / MS_PER_SECOND).toInt()
        } else {
            null
        }

    /** 0.0초는 시간이 실제로 다 됐을 때만 보이도록 0.1초 단위로 올림한다. */
    val remainingTenths: Long
        get() = (TOTAL_DURATION_MS - elapsedMs.coerceAtLeast(COUNTDOWN_MS) + MS_PER_TENTH - 1) / MS_PER_TENTH

    fun tap(): ClickerGameState {
        if (phase != ClickerGamePhase.Playing) return this
        return copy(taps = taps + 1)
    }

    fun advance(deltaMs: Long): ClickerGameState {
        if (phase == ClickerGamePhase.Finished) return this
        return copy(elapsedMs = (elapsedMs + deltaMs).coerceAtMost(TOTAL_DURATION_MS))
    }

    companion object {
        fun playing(taps: Int = 0, playedMs: Long = 0L) =
            ClickerGameState(taps = taps, elapsedMs = COUNTDOWN_MS + playedMs)

        fun finished(taps: Int) = ClickerGameState(taps = taps, elapsedMs = TOTAL_DURATION_MS)
    }
}
