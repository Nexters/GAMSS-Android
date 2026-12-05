package com.gamss.android.feature.setting.token_usage

data class TokenUsageState(
    val isLoading: Boolean = false,
    val freeUsagePercent: Int? = null,
    val paidUsagePercent: Int? = null,
    val isNetworkError: Boolean = false,
)
