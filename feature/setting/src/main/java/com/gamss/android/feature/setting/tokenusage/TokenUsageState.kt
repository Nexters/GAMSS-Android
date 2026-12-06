package com.gamss.android.feature.setting.tokenusage

data class TokenUsageState(
    val isLoading: Boolean = false,
    val freeUsagePercent: Int? = null,
    val paidUsagePercent: Int? = null,
    val isNetworkError: Boolean = false,
)
