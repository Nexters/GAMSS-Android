package com.gamss.android.feature.setting.token_usage

import androidx.lifecycle.ViewModel
import com.gamss.android.core.common.AppResult
import com.gamss.android.core.common.network.ApiException
import com.gamss.android.core.common.util.calculateFreeTokenUsagePercent
import com.gamss.android.core.common.util.calculatePaidTokenUsagePercent
import com.gamss.android.domain.usecase.GetDailyTokenUsageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import org.orbitmvi.orbit.ContainerHost
import org.orbitmvi.orbit.viewmodel.container

@HiltViewModel
class TokenUsageViewModel @Inject constructor(
    private val getDailyTokenUsageUseCase: GetDailyTokenUsageUseCase,
) : ViewModel(), ContainerHost<TokenUsageState, Unit> {
    override val container = container<TokenUsageState, Unit>(TokenUsageState())

    fun loadTokenUsage() = intent {
        if (state.isLoading) return@intent

        reduce { state.copy(isLoading = true, isNetworkError = false) }

        when (val result = getDailyTokenUsageUseCase()) {
            is AppResult.Success -> {
                val usage = result.data
                reduce {
                    state.copy(
                        isLoading = false,
                        freeUsagePercent = calculateFreeTokenUsagePercent(usage.usedTokens, usage.dailyLimit),
                        paidUsagePercent = calculatePaidTokenUsagePercent(
                            usage.usedTokens,
                            usage.dailyLimit,
                            usage.paidBalance,
                        ),
                    )
                }
            }
            is AppResult.Failure -> reduce {
                state.copy(
                    isLoading = false,
                    isNetworkError = result.throwable is ApiException.Network,
                )
            }
        }
    }
}
