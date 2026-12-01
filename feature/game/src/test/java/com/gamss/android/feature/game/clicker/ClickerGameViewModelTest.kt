package com.gamss.android.feature.game.clicker

import com.gamss.android.core.common.AppResult
import com.gamss.android.domain.game.ClickerScoreRecord
import com.gamss.android.domain.game.GetClickerTopScoresUseCase
import com.gamss.android.domain.game.RecordClickerScoreUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.orbitmvi.orbit.test.test
import java.io.IOException

class ClickerGameViewModelTest {

    private val getTopScores: GetClickerTopScoresUseCase = mockk()
    private val recordScore: RecordClickerScoreUseCase = mockk()

    private fun viewModel() = ClickerGameViewModel(getTopScores, recordScore)

    @Test
    fun `처음 열면 저장된 기록을 읽어 둔다`() = runTest {
        val saved = listOf(ClickerScoreRecord(score = 50, playedAtMillis = 1L))
        coEvery { getTopScores() } returns AppResult.Success(saved)

        viewModel().test(this) {
            runOnCreate()
            expectState { copy(topScores = saved) }
        }
    }

    @Test
    fun `게임이 끝나면 점수를 한 번 기록하고 갱신된 순위를 보여 준다`() = runTest {
        val updated = listOf(ClickerScoreRecord(score = 120, playedAtMillis = 2L))
        coEvery { recordScore(120) } returns AppResult.Success(updated)

        viewModel().test(this) {
            containerHost.onGameFinished(score = 120)
            expectState { copy(topScores = updated) }
        }

        coVerify(exactly = 1) { recordScore(120) }
    }

    @Test
    fun `기록에 실패하면 이전 목록을 유지한다`() = runTest {
        val saved = listOf(ClickerScoreRecord(score = 50, playedAtMillis = 1L))
        coEvery { getTopScores() } returns AppResult.Success(saved)
        coEvery { recordScore(120) } returns AppResult.Failure(IOException())

        viewModel().test(this) {
            runOnCreate()
            expectState { copy(topScores = saved) }
            containerHost.onGameFinished(score = 120).join()
        }
    }
}
