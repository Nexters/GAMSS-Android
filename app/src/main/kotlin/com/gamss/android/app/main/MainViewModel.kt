package com.gamss.android.app.main

import androidx.lifecycle.ViewModel
import androidx.navigation3.runtime.NavKey
import com.gamss.android.app.navigation.toScreenView
import com.gamss.android.domain.analytics.AnalyticsEvent
import com.gamss.android.domain.analytics.AnalyticsProperty
import com.gamss.android.domain.analytics.AnalyticsTracker
import com.gamss.android.domain.auth.ObserveSessionStateUseCase
import com.gamss.android.domain.auth.RestoreSessionUseCase
import com.gamss.android.domain.auth.SessionState
import com.gamss.android.domain.push.ReplyNotifier
import com.gamss.android.domain.push.SyncDeviceTokenUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import org.orbitmvi.orbit.ContainerHost
import org.orbitmvi.orbit.viewmodel.container
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val restoreSessionUseCase: RestoreSessionUseCase,
    private val observeSessionStateUseCase: ObserveSessionStateUseCase,
    private val syncDeviceTokenUseCase: SyncDeviceTokenUseCase,
    private val analyticsTracker: AnalyticsTracker,
    private val replyNotifier: ReplyNotifier,
) : ViewModel(), ContainerHost<MainState, Unit> {

    override val container = container<MainState, Unit>(MainState())

    init {
        restoreSession()
        observeSessionState()
    }

    private fun restoreSession() = intent {
        restoreSessionUseCase()
    }

    private fun observeSessionState() = intent {
        observeSessionStateUseCase().collect { sessionState ->
            reduce { state.copy(sessionState = sessionState) }
            syncDeviceTokenIfAuthenticated(sessionState)
            // 답장 알림에는 감정 기록 원문이 담겨 있어, 로그아웃한 뒤 다음 사용자에게 보이지 않게 지운다.
            if (sessionState == SessionState.Unauthenticated) replyNotifier.cancelAll()
        }
    }

    fun syncDeviceToken() = intent {
        syncDeviceTokenIfAuthenticated(state.sessionState)
    }

    fun trackScreenView(key: NavKey) {
        val screenView = key.toScreenView() ?: return
        analyticsTracker.track(
            AnalyticsEvent.SCREEN_VIEW,
            screenView.properties + (AnalyticsProperty.SCREEN to screenView.name),
        )
    }

    private suspend fun syncDeviceTokenIfAuthenticated(sessionState: SessionState) {
        if (sessionState == SessionState.Authenticated) syncDeviceTokenUseCase()
    }
}
