package com.gamss.android.data.remote.game

import com.gamss.android.data.remote.game.model.request.RecordGameRequest
import com.gamss.android.data.remote.game.model.response.GameRecordPageResponse
import com.gamss.android.data.remote.game.model.response.GameRecordResponse
import com.gamss.android.data.remote.model.response.ApiResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/** 게임은 연타 게임 하나뿐이라 경로에 게임 종류를 고정한다. */
internal interface GameRecordService {

    @POST("/api/games/clicker/records")
    suspend fun recordClickerScore(@Body request: RecordGameRequest): ApiResponse<GameRecordResponse>

    @GET("/api/games/clicker/records/me")
    suspend fun getMyClickerRecords(
        @Query("sort") sort: String,
        @Query("size") size: Int,
    ): ApiResponse<GameRecordPageResponse>
}
