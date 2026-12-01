package com.gamss.android.data.repository

import com.gamss.android.core.common.AppResult
import com.gamss.android.data.remote.game.GameRecordService
import com.gamss.android.data.remote.game.model.request.RecordGameRequest
import com.gamss.android.data.remote.game.model.response.toDomainOrNull
import com.gamss.android.data.remote.runCatchingApiCall
import com.gamss.android.data.remote.throwIfFailed
import com.gamss.android.domain.game.ClickerScoreRecord
import com.gamss.android.domain.game.ClickerScoreRepository
import javax.inject.Inject

internal class ClickerScoreRepositoryImpl @Inject constructor(
    private val gameRecordService: GameRecordService,
) : ClickerScoreRepository {

    override suspend fun record(score: Int): AppResult<Unit> = runCatchingApiCall {
        gameRecordService.recordClickerScore(RecordGameRequest(score = score)).throwIfFailed()
    }

    override suspend fun getTopScores(count: Int): AppResult<List<ClickerScoreRecord>> = runCatchingApiCall {
        val response = gameRecordService.getMyClickerRecords(sort = SORT_SCORE_DESC, size = count)
        response.throwIfFailed()
        checkNotNull(response.data) { "No available game record data" }.content.mapNotNull { it.toDomainOrNull() }
    }

    private companion object {
        const val SORT_SCORE_DESC = "SCORE_DESC"
    }
}
