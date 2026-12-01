package com.gamss.android.data.repository

import com.gamss.android.core.common.AppResult
import com.gamss.android.data.remote.game.GameRecordService
import com.gamss.android.data.remote.game.model.request.RecordGameRequest
import com.gamss.android.data.remote.game.model.response.GameRecordPageResponse
import com.gamss.android.data.remote.game.model.response.GameRecordResponse
import com.gamss.android.data.remote.model.response.ApiError
import com.gamss.android.data.remote.model.response.ApiResponse
import com.gamss.android.domain.game.ClickerScoreRecord
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClickerScoreRepositoryImplTest {

    private val gameRecordService: GameRecordService = mockk()
    private val repository = ClickerScoreRepositoryImpl(gameRecordService)

    @Test
    fun `점수를 저장한다`() = runTest {
        coEvery { gameRecordService.recordClickerScore(any()) } returns ApiResponse(success = true)

        val result = repository.record(1630)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { gameRecordService.recordClickerScore(RecordGameRequest(score = 1630)) }
    }

    @Test
    fun `저장 응답이 실패면 실패를 반환한다`() = runTest {
        coEvery { gameRecordService.recordClickerScore(any()) } returns
            ApiResponse(success = false, error = ApiError(code = "INVALID_GAME_SCORE"))

        assertTrue(repository.record(-1) is AppResult.Failure)
    }

    @Test
    fun `상위 기록을 점수 높은 순으로 요청하고 시각을 밀리초로 바꾼다`() = runTest {
        coEvery { gameRecordService.getMyClickerRecords(sort = "SCORE_DESC", size = 10) } returns ApiResponse(
            success = true,
            data = GameRecordPageResponse(
                content = listOf(GameRecordResponse(id = 1, score = 1630, playedAt = "2026-12-01T01:00:00Z")),
            ),
        )

        val result = repository.getTopScores(10)

        assertEquals(
            AppResult.Success(listOf(ClickerScoreRecord(score = 1630, playedAtMillis = 1_796_086_800_000L))),
            result,
        )
    }

    @Test
    fun `값이 빠졌거나 시각 형식이 깨진 기록은 제외한다`() = runTest {
        coEvery { gameRecordService.getMyClickerRecords(any(), any()) } returns ApiResponse(
            success = true,
            data = GameRecordPageResponse(
                content = listOf(
                    GameRecordResponse(id = 1, score = null, playedAt = "2026-12-01T01:00:00Z"),
                    GameRecordResponse(id = 2, score = 300, playedAt = "broken"),
                    GameRecordResponse(id = 3, score = 200, playedAt = "2026-12-01T01:00:00Z"),
                ),
            ),
        )

        val result = repository.getTopScores(10)

        assertEquals(listOf(200), (result as AppResult.Success).data.map { it.score })
    }
}
