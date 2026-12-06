package com.gamss.android.app.main

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEvent
import com.gamss.android.app.R
import com.gamss.android.app.navigation.Navigator
import com.gamss.android.app.navigation.bottomBarItems
import com.gamss.android.app.navigation.keys
import com.gamss.android.app.navigation.rememberNavigationState
import com.gamss.android.app.navigation.toEntries
import com.gamss.android.app.navigation.topLevelDestinations
import com.gamss.android.core.designsystem.component.GamssBottomBar
import com.gamss.android.core.designsystem.component.GamssPaperBackground
import com.gamss.android.domain.payment.BillingFlowLauncher
import com.gamss.android.feature.archive.ArchiveDetailScreen
import com.gamss.android.feature.archive.ArchiveScreen
import com.gamss.android.feature.archive.navigation.ArchiveDetailKey
import com.gamss.android.feature.archive.navigation.ArchiveKey
import com.gamss.android.feature.carddelete.CardDeleteScreen
import com.gamss.android.feature.carddelete.navigation.CardDeleteKey
import com.gamss.android.feature.chat.ChatRoomScreen
import com.gamss.android.feature.chat.ChattingListScreen
import com.gamss.android.feature.chat.navigation.ChatKey
import com.gamss.android.feature.chat.navigation.ChatRoomKey
import com.gamss.android.feature.game.GameListScreen
import com.gamss.android.feature.game.clicker.ClickerGameScreen
import com.gamss.android.feature.game.navigation.ClickerGameKey
import com.gamss.android.feature.game.navigation.GameKey
import com.gamss.android.feature.home.HomeScreen
import com.gamss.android.feature.home.navigation.HomeKey
import com.gamss.android.feature.setting.accountinfo.AccountInfoScreen
import com.gamss.android.feature.setting.main.SettingScreen
import com.gamss.android.feature.setting.navigation.AccountInfoKey
import com.gamss.android.feature.setting.navigation.NicknameChangeKey
import com.gamss.android.feature.setting.navigation.SettingKey
import com.gamss.android.feature.setting.navigation.TokenUsageKey
import com.gamss.android.feature.setting.nicknamechange.NicknameChangeScreen
import com.gamss.android.feature.setting.tokenusage.TokenUsageScreen
import com.gamss.android.feature.store.StoreScreen
import com.gamss.android.feature.store.navigation.StoreKey
import com.gamss.android.feature.webview.GamssWebPage
import com.gamss.android.feature.webview.WebViewScreen
import com.gamss.android.feature.webview.navigation.WebViewKey

@Composable
fun MainScreen(
    onScreenView: (NavKey) -> Unit,
    conversationToOpen: Long?,
    onConversationOpened: () -> Unit,
    modelDownloadPromptViewModel: ModelDownloadPromptViewModel = hiltViewModel(),
) {
    val destinations = remember { topLevelDestinations() }
    val navigationState = rememberNavigationState(
        startKey = HomeKey,
        topLevelKeys = remember(destinations) { destinations.keys() },
    )
    val navigator = remember(navigationState) { Navigator(navigationState) }
    val entries = remember(navigator) { mainEntryProvider(navigator) }
    val snackbarHostState = remember { SnackbarHostState() }

    ModelDownloadConfirmationEffect(modelDownloadPromptViewModel, snackbarHostState)
    DoubleBackToExitHandler(enabled = { !navigationState.canGoBack })
    LaunchedEffect(navigationState.currentKey) {
        onScreenView(navigationState.currentKey)
    }
    LaunchedEffect(conversationToOpen) {
        conversationToOpen ?: return@LaunchedEffect
        navigator.openFromOutside(ChatRoomKey(conversationToOpen))
        onConversationOpened()
    }

    // 종이 보드가 상태바와 탭바 뒤까지 이어져야 해서 Scaffold 바깥에 깐다.
    GamssPaperBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            // GamssBottomBar 가 navigationBarsPadding()으로 시스템 내비게이션 바를 직접 피하므로,
            // Scaffold 기본 인셋까지 함께 적용하면 이중으로 여백이 생긴다.
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (navigationState.currentKey == navigationState.currentTopLevelKey) {
                    GamssBottomBar(
                        items = destinations.bottomBarItems(),
                        selectedValue = navigationState.currentTopLevelKey,
                        onItemClick = navigator::navigate,
                    )
                }
            },
        ) { innerPadding ->
            NavDisplay(
                // 화면마다 각자 상태바를 피하게 두면 빠뜨리기 쉬우니, 탭 전환 화면들을 모두
                // 감싸는 이 지점에서 한 번에 처리한다. 배경은 GamssPaperBackground 가 Scaffold
                // 바깥에서 이미 상태바 뒤까지 이어지므로, 여기서는 콘텐츠만 아래로 민다.
                modifier = Modifier
                    .padding(innerPadding)
                    .statusBarsPadding(),
                entries = navigationState.toEntries(entryProvider = entries),
                // 최상위 탭(홈/보관함/대화/오락) 전환 기본값. 탭은 위계 없는 형제 화면이라
                // 방향성 있는 슬라이드 대신 fade-through를 쓴다. 상세 화면은 아래 entry의
                // metadata(detailTransition)가 이 기본값을 덮어쓴다.
                transitionSpec = tabFadeThroughSpec,
                popTransitionSpec = tabFadeThroughSpec,
                predictivePopTransitionSpec = { tabFadeThroughSpec(this) },
                onBack = {
                    if (navigationState.canGoBack) {
                        navigator.goBack()
                    }
                },
            )
        }
    }
}

// 화면 entry를 한곳에서 보이도록 나열하기 위해 이 함수에만 길이 제한을 제외한다.
@Suppress("LongMethod")
private fun mainEntryProvider(navigator: Navigator) = entryProvider {
    entry<StoreKey> {
        val launcher = LocalActivity.current as? BillingFlowLauncher
        StoreScreen(
            onNavigateToSetting = { navigator.navigate(SettingKey) },
            launchBillingFlow = { product, accountToken -> launcher?.launchBillingFlow(product, accountToken) },
        )
    }
    entry<HomeKey> {
        HomeScreen(
            onNavigateToSetting = { navigator.navigate(SettingKey) },
            onOpenConversation = { conversationId -> navigator.navigate(ChatRoomKey(conversationId)) },
            isActive = navigator.state.currentKey == HomeKey,
        )
    }
    entry<ArchiveKey> {
        ArchiveScreen(
            onNavigateToSetting = { navigator.navigate(SettingKey) },
            onArchiveClick = { navigator.navigate(ArchiveDetailKey(it)) },
        )
    }
    // 보관함 상세도 탭 안쪽의 상세 화면이라 다른 상세들과 같은 슬라이드를 쓴다.
    entry<ArchiveDetailKey>(metadata = detailSlideTransition) { key ->
        // 대화방에 들렀다 돌아오면 이 컴포지션이 다시 만들어진다. 그때는 이미 비어 있어야 한다.
        val droppedCardId = remember { navigator.consumeDroppedCardId() }
        val shreddedCardId = remember { navigator.consumeShreddedCardId() }
        ArchiveDetailScreen(
            emotion = key.emotion,
            droppedCardId = droppedCardId,
            shreddedCardId = shreddedCardId,
            onBackClick = navigator::goBack,
            onNavigateToCardDelete = { cardId -> navigator.navigate(CardDeleteKey(key.emotion, cardId)) },
        )
    }
    entry<SettingKey>(metadata = detailSlideTransition) {
        SettingScreen(
            onBackClick = navigator::goBack,
            onAccountInfoClick = { navigator.navigate(AccountInfoKey) },
            onServiceTermsClick = { navigator.navigate(WebViewKey(GamssWebPage.ServiceTerms)) },
            onPrivacyPolicyClick = { navigator.navigate(WebViewKey(GamssWebPage.PrivacyPolicy)) },
        )
    }
    entry<CardDeleteKey>(metadata = detailSlideTransition) { key ->
        val cardId = key.cardId
        CardDeleteScreen(
            emotion = key.emotion,
            cardId = cardId,
            onBackClick = navigator::goBack,
            // 칸을 통째로 비웠으면 돌아갈 자리가 비어 있으니 보관함 목록까지 걷어낸다.
            onDeleteComplete = if (cardId == null) {
                navigator::finishCurrentFlow
            } else {
                { navigator.finishShreddedCard(cardId) }
            },
        )
    }
    entry<AccountInfoKey>(metadata = detailSlideTransition) {
        AccountInfoScreen(
            onBackClick = navigator::goBack,
            onNicknameChangeClick = { nickname -> navigator.navigate(NicknameChangeKey(nickname)) },
            onTokenUsageClick = { navigator.navigate(TokenUsageKey) },
        )
    }
    entry<NicknameChangeKey>(metadata = detailSlideTransition) { key ->
        NicknameChangeScreen(
            currentNickname = key.currentNickname,
            onBackClick = navigator::goBack,
        )
    }
    entry<TokenUsageKey>(metadata = detailSlideTransition) {
        TokenUsageScreen(
            onBackClick = navigator::goBack,
            onPurchaseClick = { navigator.navigate(StoreKey) },
        )
    }
    entry<WebViewKey>(metadata = detailSlideTransition) { key ->
        WebViewScreen(page = key.page, onBackClick = navigator::goBack)
    }
    gameEntries(navigator)
    entry<ChatKey> {
        ChattingListScreen(
            onChatClick = { navigator.navigate(ChatRoomKey(it)) },
            onSettingClick = { navigator.navigate(SettingKey) },
        )
    }
    entry<ChatRoomKey>(metadata = detailSlideTransition) { key ->
        ChatRoomScreen(
            conversationId = key.conversationId,
            // 버린 카드가 어디로 갔는지 바로 보여 준다.
            onCardDiscard = { emotion, cardId ->
                navigator.openDroppedCard(ArchiveKey, ArchiveDetailKey(emotion), cardId)
            },
            onBackClick = navigator::goBack,
            onNavigateToStore = { navigator.navigate(StoreKey) },
            isInBackStack = { navigator.state.subStacks.values.any { key in it } },
            isActive = navigator.state.currentKey == key,
        )
    }
}

private fun EntryProviderScope<NavKey>.gameEntries(navigator: Navigator) {
    entry<GameKey> {
        GameListScreen(
            onNavigateToSetting = { navigator.navigate(SettingKey) },
            onClickerGameClick = { navigator.navigate(ClickerGameKey) },
        )
    }
    entry<ClickerGameKey>(metadata = detailSlideTransition) {
        ClickerGameScreen(onBackClick = navigator::goBack)
    }
}

/**
 * 최상위 탭(홈/보관함/대화/오락) 간 전환에 쓰는 기본 트랜지션.
 * 탭은 위계 없는 형제 화면이라 방향성 있는 슬라이드 대신 fade-through를 쓴다.
 */
private val tabFadeThroughSpec: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform = {
    fadeIn(tween(220, delayMillis = 90)) togetherWith fadeOut(tween(90))
}

/**
 * 탭 내부의 상세 화면(Setting/AccountInfo/NicknameChange/ChatRoom/WebView) push·pop 전용
 * 트랜지션. 계층 이동이라는 방향감을 주기 위해 좌우 슬라이드(shared axis X)를 쓴다.
 *
 * slideIntoContainer/slideOutOfContainer는 initialOffset/targetOffset을 안 주면 화면 폭 전체를
 * 미는 거리로 슬라이드한다 — Material의 shared axis X는 폭 전체가 아니라 일부만 이동해야 가벼운
 * 느낌이 나는데, 전체 폭을 밀면 같은 duration이어도 이동 거리가 커서 둔탁하고 느리게 느껴진다.
 * DETAIL_TRANSITION_SLIDE_FRACTION으로 이동 거리를 줄이고, duration도 같이 낮춘다.
 *
 * 트리거 경로마다 참조하는 spec이 달라서, 셋 다 지정하지 않으면 모션이 갈립니다.
 */
private val detailSlideTransition: Map<String, Any> = NavDisplay.transitionSpec {
    (
        slideIntoContainer(
            SlideDirection.Start,
            tween(DETAIL_TRANSITION_DURATION_MILLIS),
            initialOffset = { fullWidth -> fullWidth / DETAIL_TRANSITION_SLIDE_FRACTION },
        ) + fadeIn(tween(DETAIL_TRANSITION_DURATION_MILLIS))
        ) togetherWith
        (
            slideOutOfContainer(
                SlideDirection.Start,
                tween(DETAIL_TRANSITION_DURATION_MILLIS),
                targetOffset = { fullWidth -> fullWidth / DETAIL_TRANSITION_SLIDE_FRACTION },
            ) + fadeOut(tween(DETAIL_TRANSITION_EXIT_FADE_DURATION_MILLIS))
            )
} + NavDisplay.popTransitionSpec {
    (
        slideIntoContainer(
            SlideDirection.End,
            tween(DETAIL_TRANSITION_DURATION_MILLIS),
            initialOffset = { fullWidth -> fullWidth / DETAIL_TRANSITION_SLIDE_FRACTION },
        ) + fadeIn(tween(DETAIL_TRANSITION_DURATION_MILLIS))
        ) togetherWith
        (
            slideOutOfContainer(
                SlideDirection.End,
                tween(DETAIL_TRANSITION_DURATION_MILLIS),
                targetOffset = { fullWidth -> fullWidth / DETAIL_TRANSITION_SLIDE_FRACTION },
            ) + fadeOut(tween(DETAIL_TRANSITION_EXIT_FADE_DURATION_MILLIS))
            )
} + NavDisplay.predictivePopTransitionSpec { swipeEdge ->
    val towards = if (swipeEdge == NavigationEvent.EDGE_RIGHT) SlideDirection.Start else SlideDirection.End
    (
        slideIntoContainer(
            towards,
            tween(DETAIL_TRANSITION_DURATION_MILLIS),
            initialOffset = { fullWidth -> fullWidth / DETAIL_TRANSITION_SLIDE_FRACTION },
        ) + fadeIn(tween(DETAIL_TRANSITION_DURATION_MILLIS))
        ) togetherWith
        (
            slideOutOfContainer(
                towards,
                tween(DETAIL_TRANSITION_DURATION_MILLIS),
                targetOffset = { fullWidth -> fullWidth / DETAIL_TRANSITION_SLIDE_FRACTION },
            ) + fadeOut(tween(DETAIL_TRANSITION_EXIT_FADE_DURATION_MILLIS))
            )
}

private const val DETAIL_TRANSITION_DURATION_MILLIS = 240
private const val DETAIL_TRANSITION_EXIT_FADE_DURATION_MILLIS = 120

// 화면 폭의 1/4만 슬라이드한다(= shared axis X). 폭 전체를 밀지 않아야 가볍게 느껴진다.
private const val DETAIL_TRANSITION_SLIDE_FRACTION = 4

/**
 * 홈 루트에서는 NavDisplay의 previousEntries가 비어 자체 back handler가 꺼지므로 이 handler가 받습니다.
 */
@Composable
private fun DoubleBackToExitHandler(enabled: () -> Boolean) {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val toast = remember(context) {
        Toast.makeText(context, R.string.back_press_exit_confirm, Toast.LENGTH_SHORT)
    }
    var lastBackPressedAt by remember { mutableLongStateOf(NO_BACK_PRESS) }
    val isEnabled = enabled()

    // 다른 화면을 거쳐 돌아오면 직전 경고는 무효입니다. 남겨두면 경고 없이 종료됩니다.
    LaunchedEffect(isEnabled) {
        if (!isEnabled) lastBackPressedAt = NO_BACK_PRESS
    }

    BackHandler(enabled = isEnabled) {
        val now = SystemClock.elapsedRealtime()
        val withinWindow = lastBackPressedAt != NO_BACK_PRESS && now - lastBackPressedAt <= EXIT_CONFIRM_WINDOW_MS
        if (withinWindow) {
            // 취소하지 않으면 앱이 사라진 뒤에도 런처 위에 남습니다.
            toast.cancel()
            activity?.finish()
        } else {
            lastBackPressedAt = now
            toast.show()
        }
    }
}

/**
 * emotion/summary 온디바이스 모델 중 하나라도 셀룰러/크기 확인이 필요해지면 스낵바를 띄운다.
 * 상태 기반이라 한 세션에서 여러 번(예: emotion 이 먼저, summary 가 나중에) 뜰 수 있다 —
 * [needsUserConfirmation] 가 다시 true 가 될 때마다 재노출된다.
 */
@Composable
private fun ModelDownloadConfirmationEffect(
    viewModel: ModelDownloadPromptViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val activity = LocalActivity.current
    val needsConfirmation by viewModel.needsUserConfirmation.collectAsState()
    val message = stringResource(R.string.model_download_message)
    val actionLabel = stringResource(R.string.model_download_action)

    LaunchedEffect(needsConfirmation, activity) {
        if (!needsConfirmation || activity == null) return@LaunchedEffect

        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = actionLabel,
            withDismissAction = true,
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.onConfirmDownload(activity)
        }
    }
}

private const val NO_BACK_PRESS = 0L
private const val EXIT_CONFIRM_WINDOW_MS = 2000L
