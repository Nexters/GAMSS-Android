package com.gamss.android.app.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.gamss.android.app.R
import com.gamss.android.app.main.MainScreen
import com.gamss.android.app.main.MainViewModel
import com.gamss.android.core.designsystem.component.GamssPaperBackground
import com.gamss.android.domain.auth.SessionState
import com.gamss.android.feature.login.LoginScreen
import com.gamss.android.feature.login.navigation.LoginKey
import com.gamss.android.feature.onboarding.OnboardingScreen
import com.gamss.android.feature.onboarding.navigation.OnboardingKey
import org.orbitmvi.orbit.compose.collectAsState

@Composable
fun GamssRootNavHost(
    conversationToOpen: Long?,
    onConversationOpened: () -> Unit,
    mainViewModel: MainViewModel = hiltViewModel(),
) {
    val state by mainViewModel.collectAsState()

    LifecycleStartEffect(Unit) {
        mainViewModel.syncDeviceToken()
        onStopOrDispose { }
    }

    when (state.sessionState) {
        // 스플래시 윈도우 배경과 같은 색을 깔아 넘어올 때 색이 튀지 않게 한다.
        SessionState.Loading -> GamssPaperBackground {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }

        else -> RootNavDisplay(
            sessionState = state.sessionState,
            onScreenView = mainViewModel::trackScreenView,
            conversationToOpen = conversationToOpen,
            onConversationOpened = onConversationOpened,
        )
    }
}

@Composable
private fun RootNavDisplay(
    sessionState: SessionState,
    onScreenView: (NavKey) -> Unit,
    conversationToOpen: Long?,
    onConversationOpened: () -> Unit,
) {
    val initialKey = if (sessionState == SessionState.Authenticated) MainKey else LoginKey
    val backStack = rememberNavBackStack(initialKey)
    val currentKey = backStack.lastOrNull()
    LaunchedEffect(currentKey) {
        currentKey?.let(onScreenView)
    }

    fun replaceRoot(destination: NavKey) {
        if (backStack.lastOrNull() != destination) {
            backStack.clear()
            backStack.add(destination)
        }
    }

    LaunchedEffect(sessionState) {
        // 로그인 성공 시에는 LoginResult.isFirstLogin 분기를 기다린다. 세션 상태만 보고 Main으로
        // 보내면 온보딩 콜백과 경쟁하므로, 이 effect는 세션 만료/로그아웃만 처리한다.
        if (sessionState == SessionState.Unauthenticated) {
            replaceRoot(LoginKey)
        }
    }
    // 로그인 화면에서 누른 이전 계정의 답장 알림을 다음 로그인에서 열지 않는다.
    LaunchedEffect(sessionState, conversationToOpen) {
        if (sessionState == SessionState.Unauthenticated && conversationToOpen != null) onConversationOpened()
    }

    val entries = rememberDecoratedNavEntries(
        backStack = backStack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
            rememberViewModelStoreNavEntryDecorator<NavKey>(),
        ),
        entryProvider = entryProvider {
            entry<LoginKey> {
                LoginScreen(
                    googleWebClientId = stringResource(R.string.default_web_client_id),
                    onLoginSuccess = { isFirstLogin ->
                        replaceRoot(if (isFirstLogin) OnboardingKey else MainKey)
                    },
                )
            }
            entry<OnboardingKey> {
                OnboardingScreen(onComplete = { replaceRoot(MainKey) })
            }
            entry<MainKey> {
                MainScreen(
                    onScreenView = onScreenView,
                    conversationToOpen = conversationToOpen,
                    onConversationOpened = onConversationOpened,
                )
            }
        },
    )

    NavDisplay(
        entries = entries,
        transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
        popTransitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
        onBack = {
            if (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
        },
    )
}
