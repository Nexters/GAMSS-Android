package com.gamss.android.domain.game

import com.gamss.android.core.common.AppResult

interface ClickerScoreRepository {

    suspend fun record(score: Int): AppResult<Unit>

    /** 점수가 높은 순이고, 점수가 같으면 최근 기록이 앞선다. */
    suspend fun getTopScores(count: Int): AppResult<List<ClickerScoreRecord>>
}
