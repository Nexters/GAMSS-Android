package com.gamss.android.domain.game

import com.gamss.android.core.common.AppResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class RecordClickerScoreUseCaseTest {

    private val topScores = listOf(ClickerScoreRecord(score = 120, playedAtMillis = 1L))

    @Test
    fun `저장에 성공하면 상위 기록을 다시 조회해 반환한다`() = runTest {
        val repository = FakeClickerScoreRepository(recordResult = AppResult.Success(Unit), topScores = topScores)

        val result = RecordClickerScoreUseCase(repository)(120)

        assertEquals(AppResult.Success(topScores), result)
        assertEquals(listOf(120), repository.recordedScores)
        assertEquals(listOf(CLICKER_TOP_SCORE_COUNT), repository.requestedCounts)
    }

    @Test
    fun `저장에 실패하면 조회하지 않고 실패를 반환한다`() = runTest {
        val failure = AppResult.Failure(IOException())
        val repository = FakeClickerScoreRepository(recordResult = failure, topScores = topScores)

        val result = RecordClickerScoreUseCase(repository)(120)

        assertEquals(failure, result)
        assertEquals(emptyList<Int>(), repository.requestedCounts)
    }

    private class FakeClickerScoreRepository(
        private val recordResult: AppResult<Unit>,
        private val topScores: List<ClickerScoreRecord>,
    ) : ClickerScoreRepository {
        val recordedScores = mutableListOf<Int>()
        val requestedCounts = mutableListOf<Int>()

        override suspend fun record(score: Int): AppResult<Unit> {
            recordedScores += score
            return recordResult
        }

        override suspend fun getTopScores(count: Int): AppResult<List<ClickerScoreRecord>> {
            requestedCounts += count
            return AppResult.Success(topScores)
        }
    }
}
