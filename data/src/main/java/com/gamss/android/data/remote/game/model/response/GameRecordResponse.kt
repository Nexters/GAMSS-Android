package com.gamss.android.data.remote.game.model.response

import com.gamss.android.domain.game.ClickerScoreRecord
import kotlinx.serialization.Serializable
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

@Serializable
internal data class GameRecordResponse(
    val id: Long? = null,
    val score: Int? = null,
    val playedAt: String? = null,
)

/** 페이지 정보는 쓰지 않아 목록만 받는다. */
@Serializable
internal data class GameRecordPageResponse(
    val content: List<GameRecordResponse> = emptyList(),
)

// 값이 빠졌거나 시각 형식이 깨진 기록은 목록에서 제외하고 나머지 기록은 보여 준다.
internal fun GameRecordResponse.toDomainOrNull(): ClickerScoreRecord? {
    val playedAtMillis = parseEpochMillis(playedAt)
    if (score == null || playedAtMillis == null) return null
    return ClickerScoreRecord(score = score, playedAtMillis = playedAtMillis)
}

private fun parseEpochMillis(raw: String?): Long? =
    try {
        raw?.let { OffsetDateTime.parse(it).toInstant().toEpochMilli() }
    } catch (_: DateTimeParseException) {
        null
    }
