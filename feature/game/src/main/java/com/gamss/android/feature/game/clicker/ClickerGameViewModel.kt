package com.gamss.android.feature.game.clicker

import androidx.lifecycle.ViewModel
import com.gamss.android.core.common.getOrNull
import com.gamss.android.domain.game.GetClickerTopScoresUseCase
import com.gamss.android.domain.game.RecordClickerScoreUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.orbitmvi.orbit.ContainerHost
import org.orbitmvi.orbit.viewmodel.container
import javax.inject.Inject

/**
 * 저장이나 조회에 실패하면 이전 목록을 그대로 보여 준다.
 * 늦게 도착한 이전 응답이 새 목록을 덮지 않도록 조회와 저장은 순서대로 처리한다.
 */
@HiltViewModel
class ClickerGameViewModel @Inject constructor(
    private val getTopScores: GetClickerTopScoresUseCase,
    private val recordScore: RecordClickerScoreUseCase,
) : ViewModel(), ContainerHost<ClickerScoreState, Nothing> {

    private val topScoresMutex = Mutex()

    // 끝난 상태로 복원된 화면은 기록을 다시 남기지 않으므로, 팝업에 보일 목록을 서버에서 읽어 둔다.
    override val container = container<ClickerScoreState, Nothing>(ClickerScoreState()) {
        topScoresMutex.withLock {
            getTopScores().getOrNull()?.let { topScores -> reduce { state.copy(topScores = topScores) } }
        }
    }

    // 누르지 않고 끝난 판은 기록하지 않는다. 팝업이 뜨자마자 화면을 나가도 저장은 끝까지 보낸다.
    fun onGameFinished(score: Int) = intent {
        if (score == 0) return@intent
        // 앞선 조회를 기다리는 동안 화면을 나가도 저장이 빠지지 않도록 잠금 대기까지 취소하지 않는다.
        val topScores = withContext(NonCancellable) {
            topScoresMutex.withLock { recordScore(score) }
        }.getOrNull() ?: return@intent
        reduce { state.copy(topScores = topScores) }
    }
}
