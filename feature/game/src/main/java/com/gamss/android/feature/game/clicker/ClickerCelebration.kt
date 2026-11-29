package com.gamss.android.feature.game.clicker

// 게이지를 채우면 메모지 모션, 완료 보너스, 남은 시간 보너스 순서로 보여 준 뒤 점수 팝업을 띄운다.
internal const val CELEBRATION_MS = 2_000
private const val NOTE_MOTION_MS = 800
private const val CLEAR_BONUS_START_MS = 800
private const val CLEAR_BONUS_END_MS = 1_100
private const val TIME_BONUS_START_MS = 1_200
private const val TIME_BONUS_END_MS = 1_800

internal fun noteMotionProgress(celebrationMs: Int): Float =
    (celebrationMs.toFloat() / NOTE_MOTION_MS).coerceIn(0f, 1f)

internal fun isClearBonusShown(celebrationMs: Int): Boolean = celebrationMs >= CLEAR_BONUS_START_MS

internal fun isTimeBonusShown(celebrationMs: Int): Boolean = celebrationMs >= TIME_BONUS_START_MS

internal fun ClickerGameState.displayedScore(celebrationMs: Int): Int {
    if (!isCleared) return score
    return taps +
        countUp(CLEAR_BONUS, celebrationMs, CLEAR_BONUS_START_MS, CLEAR_BONUS_END_MS) +
        countUp(timeBonus, celebrationMs, TIME_BONUS_START_MS, TIME_BONUS_END_MS)
}

private fun countUp(bonus: Int, nowMs: Int, startMs: Int, endMs: Int): Int = when {
    nowMs <= startMs -> 0
    nowMs >= endMs -> bonus
    else -> bonus * (nowMs - startMs) / (endMs - startMs)
}
