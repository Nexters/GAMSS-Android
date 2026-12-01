package com.gamss.android.data.remote.game.model.request

import kotlinx.serialization.Serializable

@Serializable
internal data class RecordGameRequest(
    val score: Int,
)
