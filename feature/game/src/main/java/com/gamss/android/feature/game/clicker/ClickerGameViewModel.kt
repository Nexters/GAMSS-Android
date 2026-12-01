package com.gamss.android.feature.game.clicker

import androidx.lifecycle.ViewModel
import com.gamss.android.core.common.getOrNull
import com.gamss.android.domain.game.GetClickerTopScoresUseCase
import com.gamss.android.domain.game.RecordClickerScoreUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import org.orbitmvi.orbit.ContainerHost
import org.orbitmvi.orbit.viewmodel.container
import javax.inject.Inject

/** 저장이나 조회에 실패하면 이전 목록을 그대로 보여 준다. */
@HiltViewModel
class ClickerGameViewModel @Inject constructor(
    private val getTopScores: GetClickerTopScoresUseCase,
    private val recordScore: RecordClickerScoreUseCase,
) : ViewModel(), ContainerHost<ClickerScoreState, Nothing> {

    // 끝난 상태로 복원된 화면은 기록을 다시 남기지 않으므로, 팝업에 보일 목록을 서버에서 읽어 둔다.
    override val container = container<ClickerScoreState, Nothing>(ClickerScoreState()) {
        getTopScores().getOrNull()?.let { topScores -> reduce { state.copy(topScores = topScores) } }
    }

    fun onGameFinished(score: Int) = intent {
        recordScore(score).getOrNull()?.let { topScores -> reduce { state.copy(topScores = topScores) } }
    }
}
