package com.gamss.android.domain.game

import com.gamss.android.core.common.AppResult
import com.gamss.android.domain.usecase.NoParamUseCase
import javax.inject.Inject

class GetClickerTopScoresUseCase @Inject constructor(
    private val repository: ClickerScoreRepository,
) : NoParamUseCase<AppResult<List<ClickerScoreRecord>>> {

    override suspend fun invoke(): AppResult<List<ClickerScoreRecord>> =
        repository.getTopScores(CLICKER_TOP_SCORE_COUNT)
}
