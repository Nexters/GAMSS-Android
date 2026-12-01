package com.gamss.android.domain.game

import com.gamss.android.core.common.AppResult
import com.gamss.android.domain.usecase.UseCase
import javax.inject.Inject

const val CLICKER_TOP_SCORE_COUNT = 10

/** 점수를 저장한 뒤 방금 점수가 반영된 상위 기록을 다시 조회한다. */
class RecordClickerScoreUseCase @Inject constructor(
    private val repository: ClickerScoreRepository,
) : UseCase<Int, AppResult<List<ClickerScoreRecord>>> {

    override suspend fun invoke(params: Int): AppResult<List<ClickerScoreRecord>> =
        when (val recorded = repository.record(params)) {
            is AppResult.Success -> repository.getTopScores(CLICKER_TOP_SCORE_COUNT)
            is AppResult.Failure -> recorded
        }
}
