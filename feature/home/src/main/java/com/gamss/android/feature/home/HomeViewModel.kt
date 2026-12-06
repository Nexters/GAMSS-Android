package com.gamss.android.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gamss.android.core.common.AppResult
import com.gamss.android.core.common.network.ApiException
import com.gamss.android.domain.analytics.AnalyticsEvent
import com.gamss.android.domain.analytics.AnalyticsTracker
import com.gamss.android.domain.conversation.ConversationSession
import com.gamss.android.domain.conversation.MAX_MESSAGE_LENGTH
import com.gamss.android.domain.conversation.takeWithinMessageLimit
import com.gamss.android.domain.emotion.EmotionCharacter
import com.gamss.android.domain.push.ReplyNotifier
import com.gamss.android.domain.safety.DetectRiskInTextUseCase
import com.gamss.android.domain.safety.RiskLevel
import com.gamss.android.domain.user.GetUserInfoUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import org.orbitmvi.orbit.ContainerHost
import org.orbitmvi.orbit.blockingIntent
import org.orbitmvi.orbit.viewmodel.container
import javax.inject.Inject

internal const val LAST_CHARACTER_BLOCKED = "한 명은 남겨 주세요"
internal const val SEND_FAILED = "보내지 못했어요. 잠시 후 다시 시도해 주세요."
internal const val SEND_NETWORK_FAILED = "네트워크 연결 상태를 확인해주세요."
internal val MESSAGE_LENGTH_EXCEEDED = "메시지는 ${MAX_MESSAGE_LENGTH}자까지 입력할 수 있어요."

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getUserInfoUseCase: GetUserInfoUseCase,
    private val session: ConversationSession,
    private val detectRiskInText: DetectRiskInTextUseCase,
    private val analyticsTracker: AnalyticsTracker,
    private val replyNotifier: ReplyNotifier,
) : ViewModel(), ContainerHost<HomeState, HomeSideEffect> {

    private val _openConversationEvents = MutableSharedFlow<Long>(replay = 0)
    val openConversationEvents = _openConversationEvents.asSharedFlow()

    override val container = container<HomeState, HomeSideEffect>(HomeState())

    fun loadUserInfo() = intent {
        when (val result = getUserInfoUseCase()) {
            is AppResult.Success -> reduce { state.copy(userInfo = UserInfoState.Loaded(result.data.nickname)) }
            is AppResult.Failure -> reduce {
                when {
                    // 실패해도 기존 닉네임은 지우지 않는다. 갱신 시도가 화면에 이미 보이던 값을 날리면 안 된다.
                    state.userInfo is UserInfoState.Loaded -> state
                    result.throwable is ApiException.Network -> state.copy(
                        userInfo = UserInfoState.NetworkError,
                        isEmotionPickerExpanded = false,
                    )
                    else -> state.copy(userInfo = UserInfoState.Loaded(nickname = null))
                }
            }
        }
    }

    fun navigateToSetting() = intent {
        postSideEffect(HomeSideEffect.NavigateToSetting)
    }

    fun onInputChange(text: String) = blockingIntent {
        val limited = text.takeWithinMessageLimit()
        // 잘린 결과가 넣어 둔 값과 같으면 상한에 붙은 채 계속 치는 중이다. 넘어서는 순간에만 알린다.
        val crossedLimit = limited != text && limited != state.input
        reduce { state.copy(input = limited) }

        if (crossedLimit) postSideEffect(HomeSideEffect.ShowToast(MESSAGE_LENGTH_EXCEEDED))
    }

    fun onRiskDialogDismiss() = intent {
        // 닫기가 겹쳐 들어와도 이동은 한 번만 나가도록 읽기와 비우기를 한 reduce 안에서 끝낸다.
        var toOpen: Long? = null
        reduce {
            toOpen = state.conversationToOpen
            state.copy(riskDetection = null, conversationToOpen = null)
        }
        toOpen?.let { _openConversationEvents.emit(it) }
    }

    fun onEmotionPickerToggle() = intent {
        reduce { state.copy(isEmotionPickerExpanded = !state.isEmotionPickerExpanded) }
    }

    // 닫기는 토글과 나눠 둔다. 바깥 탭과 뒤로가기가 겹쳐 들어와도 다시 열리면 안 된다.
    fun onEmotionPickerDismiss() = intent {
        reduce { state.copy(isEmotionPickerExpanded = false) }
    }

    fun onEmotionToggle(character: EmotionCharacter) = intent {
        // 검사와 갱신을 한 reduce 안에서 끝낸다. 연타로 마지막 하나까지 빠지면 서버가 거부한다.
        var blocked = false
        reduce {
            val removing = character in state.selectedCharacters
            blocked = removing && state.selectedCharacters.size == 1
            when {
                blocked -> state
                removing -> state.copy(selectedCharacters = state.selectedCharacters - character)
                else -> state.copy(selectedCharacters = state.selectedCharacters + character)
            }
        }
        if (blocked) postSideEffect(HomeSideEffect.ShowToast(LAST_CHARACTER_BLOCKED))
    }

    /**
     * 대화를 여기서 만들고 id 만 넘긴다. 대화방이 만들게 하면 그 화면이 "새로 만들기"와 "열기"를
     * 겸하게 되고, 문구를 NavKey 에 실어 나르느라 중복 전송 가드가 줄줄이 따라붙는다.
     */
    fun onSubmit() = intent {
        // 검사와 비우기를 한 reduce 안에서 끝낸다. reduce 는 CAS 재시도로 여러 번 실행되고
        // 마지막 실행만 커밋되므로, 보낼 값은 밖으로 빼서 그 커밋본을 읽는다.
        var pending: String? = null
        var excluded: Set<EmotionCharacter> = emptySet()
        reduce {
            pending = state.input.takeIf { it.isNotBlank() && !state.isSending }
            excluded = state.excludedCharacters
            if (pending == null) state else state.copy(isSending = true, isEmotionPickerExpanded = false)
        }
        val message = pending ?: return@intent
        analyticsTracker.track(AnalyticsEvent.HOME_SUBMIT)

        // 대화가 만들어지기 전에 검사한다. CRITICAL 이면 서버로 보내지 않고 입력도 남겨 둔다.
        // WARNING 은 그대로 보내되, 안내를 닫은 뒤에야 대화방으로 넘어간다.
        val detection = detectRiskInText(message)
        if (detection.shouldBlock) {
            analyticsTracker.track(AnalyticsEvent.HOME_SUBMIT_BLOCKED)
            reduce { state.copy(isSending = false, riskDetection = detection) }
            return@intent
        }

        val result = session.send(
            conversationId = null,
            content = message,
            replyToMessageId = null,
            excludeCharacters = excluded,
        )
        reduce { state.copy(isSending = false) }

        when (result) {
            is AppResult.Success -> {
                // 제목 예약과 온디바이스 후처리다. 기다리지 않는다. 제목 반영은 데이터 계층이
                // applicationScope 로 돌려서 이 화면을 벗어나도 끊기지 않는다.
                viewModelScope.launch { session.finishSend() }
                val conversationId = result.data.message.conversationId
                // 백그라운드에서는 컴포지션이 멈춰 채팅방이 열리지 않으므로 답장 알림을 여기서 띄운다.
                if (!replyNotifier.isAppInForeground && result.data.comments.isNotEmpty()) {
                    replyNotifier.notify(conversationId, result.data.comments)
                }
                // 안내는 이동 이벤트가 아니라 상태에 싣는다. 이벤트는 구독자가 없으면 버려지므로
                // 응답을 기다리는 사이 탭을 옮기면 안내를 한 번도 못 보게 된다.
                if (detection.level != RiskLevel.NONE) {
                    reduce { state.copy(input = "", riskDetection = detection, conversationToOpen = conversationId) }
                } else {
                    reduce { state.copy(input = "") }
                    _openConversationEvents.emit(conversationId)
                }
            }
            // 입력은 남겨 둔다. 실패한 문구를 다시 치게 하면 안 된다.
            is AppResult.Failure -> {
                analyticsTracker.track(AnalyticsEvent.HOME_SUBMIT_FAIL)
                postSideEffect(HomeSideEffect.ShowToast(result.throwable.toSendFailureMessage()))
            }
        }
    }

    private fun Throwable.toSendFailureMessage(): String = when (this) {
        is ApiException.Network -> SEND_NETWORK_FAILED
        else -> SEND_FAILED
    }
}
