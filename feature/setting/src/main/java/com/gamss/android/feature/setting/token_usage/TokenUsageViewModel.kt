package com.gamss.android.feature.setting.token_usage

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import org.orbitmvi.orbit.ContainerHost
import org.orbitmvi.orbit.viewmodel.container

@HiltViewModel
class TokenUsageViewModel @Inject constructor(

): ViewModel(), ContainerHost<TokenUsageState, TokenUsageSideEffect> {
    override val container = container<TokenUsageState, TokenUsageSideEffect>(TokenUsageState())



}