package com.gamss.android.feature.game.clicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClickerCelebrationTest {

    // 12.3초 남기고 채움: 시간 보너스 1230
    private val cleared = ClickerGameState.playing(taps = FULL_GAUGE_TAPS - 1, playedMs = 17_700L).tap()

    @Test
    fun `점수판은 누른 횟수에서 시작해 클리어 보너스 다음 시간 보너스를 더한다`() {
        assertEquals(FULL_GAUGE_TAPS, cleared.displayedScore(0))
        assertEquals(FULL_GAUGE_TAPS, cleared.displayedScore(800))
        assertEquals(FULL_GAUGE_TAPS + CLEAR_BONUS / 2, cleared.displayedScore(1_100))
        assertEquals(FULL_GAUGE_TAPS + CLEAR_BONUS, cleared.displayedScore(2_000))
        assertEquals(FULL_GAUGE_TAPS + CLEAR_BONUS + 615, cleared.displayedScore(2_600))
        assertEquals(cleared.score, cleared.displayedScore(3_200))
        assertEquals(cleared.score, cleared.displayedScore(CELEBRATION_MS))
    }

    @Test
    fun `채우지 못한 게임은 바로 최종 점수를 보여 준다`() {
        val timeUp = ClickerGameState.finished(taps = 120)

        assertEquals(120, timeUp.displayedScore(0))
    }

    @Test
    fun `보너스 문구는 순서대로 나타난다`() {
        assertFalse(isClearBonusShown(799))
        assertTrue(isClearBonusShown(800))
        assertFalse(isTimeBonusShown(1_999))
        assertTrue(isTimeBonusShown(2_000))
    }

    @Test
    fun `메모지 모션은 앞부분에서 끝난다`() {
        assertEquals(0f, noteMotionProgress(0), 0.0001f)
        assertEquals(0.5f, noteMotionProgress(400), 0.0001f)
        assertEquals(1f, noteMotionProgress(CELEBRATION_MS), 0.0001f)
    }
}
