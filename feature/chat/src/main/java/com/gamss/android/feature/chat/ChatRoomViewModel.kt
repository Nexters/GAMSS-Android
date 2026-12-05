package com.gamss.android.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gamss.android.core.common.AppResult
import com.gamss.android.core.common.util.formatKoreanTime
import com.gamss.android.domain.analytics.AnalyticsEvent
import com.gamss.android.domain.analytics.AnalyticsProperty
import com.gamss.android.domain.analytics.AnalyticsTracker
import com.gamss.android.domain.analytics.analyticsValue
import com.gamss.android.domain.card.CardNotRetryableException
import com.gamss.android.domain.conversation.CommentGenerationStatus
import com.gamss.android.domain.conversation.ConversationSession
import com.gamss.android.domain.conversation.Message
import com.gamss.android.domain.conversation.MessageSender
import com.gamss.android.domain.conversation.nextCommentRevealGapMillis
import com.gamss.android.domain.conversation.takeWithinMessageLimit
import com.gamss.android.domain.push.ReplyNotifier
import com.gamss.android.domain.repository.TokenUsageRefreshNotifier
import com.gamss.android.domain.safety.DetectRiskInTextUseCase
import com.gamss.android.domain.safety.RiskLevel
import com.gamss.android.domain.usecase.GetDailyTokenUsageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.orbitmvi.orbit.ContainerHost
import org.orbitmvi.orbit.blockingIntent
import org.orbitmvi.orbit.syntax.Syntax
import org.orbitmvi.orbit.viewmodel.container
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

private typealias ChatRoomSyntax = Syntax<ChatRoomState, ChatRoomSideEffect>

// 화면 이벤트마다 intent 함수를 하나씩 두는 구조라 함수 수가 기준(30)에 닿는다. 상점 이동 전 팝업 닫기
// (onTokenUsagePopupDismiss)를 추가하며 넘었고, 책임 분리 없이 함수만 쪼개는 것을 피하려고 이 클래스에서만 제외한다.
@Suppress("TooManyFunctions")
@HiltViewModel
class ChatRoomViewModel @Inject constructor(
    private val session: ConversationSession,
    private val tokenUsageRefreshNotifier: TokenUsageRefreshNotifier,
    private val detectRiskInText: DetectRiskInTextUseCase,
    private val getDailyTokenUsageUseCase: GetDailyTokenUsageUseCase,
    private val analyticsTracker: AnalyticsTracker,
    private val replyNotifier: ReplyNotifier,
) : ViewModel(),
    ContainerHost<ChatRoomState, ChatRoomSideEffect> {

    override val container = container<ChatRoomState, ChatRoomSideEffect>(ChatRoomState())

    /** 구성 변경으로 화면이 다시 그려져도 서버를 다시 부르지 않는다. */
    private var started = false

    @Volatile
    private var revealJob: Job? = null

    @Volatile
    private var tokenAlertJob: Job? = null

    // 화면이 보이는지는 컴포지션에만 있어 ViewModel 이 직접 읽을 수 없다. 답장이 도착하는 시점에 알아야 해서 저장한다.
    @Volatile
    private var isScreenShown = true

    /** 서버 응답 전에 먼저 그리는 내 메시지의 임시 id. 서버 id(양수)와 겹치지 않게 음수를 쓴다. */
    private val localMessageIdCounter = AtomicLong(-1)

    fun start(conversationId: Long) {
        if (started) return
        started = true
        loadMessages(conversationId)
        observeTokenExhausted()
        // 방에 들어오자마자 소진 여부를 알아야 전송 버튼을 처음부터 올바르게 잠글 수 있다 —
        // 이전에 이미 소진된 채로 재입장한 경우, 한 번도 안 보내봤어도 버튼이 바로 잠겨야 한다.
        tokenUsageRefreshNotifier.requestRefresh()
        // 결과를 기다리지 않는다 — 채팅방에 들어온 시점부터 온디바이스 모델 다운로드를 미리
        // 걸어둬 첫 메시지/카드 생성 시점엔 이미 받아져 있을 확률을 높이는 순수 최적화용 호출이다.
        viewModelScope.launch { session.prefetchOnDeviceModels() }
    }

    /**
     * [tokenUsageRefreshNotifier]의 알림(LOW/EXHAUSTED)을 토스트로 옮긴다. EXHAUSTED를 여기서
     * 다루는 이유: [CommentGenerationStatus.LIMIT_EXCEEDED]는 "이미 소진된 채로 보냈다"는
     * 신호라 막 소진된 순간을 놓친다 — 실측(exceeded)을 보는 이 스트림이 유일한 소스다(아래
     * [onSend] 참고).
     *
     * alerts는 Channel이라 값을 그 순간 receive() 중인 구독자 한 곳에만 준다. 백스택에 남은
     * 다른 채팅방이 먼저 가로채지 않도록, [start]가 아니라 화면이 RESUMED일 때만 구독한다.
     */
    fun onScreenResumed() {
        if (tokenAlertJob?.isActive == true) return
        tokenAlertJob = intent {
            tokenUsageRefreshNotifier.alerts.collect { alert ->
                postSideEffect(ChatRoomSideEffect.ShowTokenUsageAlert(alert))
            }
        }
    }

    fun onScreenPaused() {
        tokenAlertJob?.cancel()
        tokenAlertJob = null
    }

    fun onScreenShown(conversationId: Long) {
        isScreenShown = true
        replyNotifier.cancel(conversationId)
    }

    /** 방이 열린 채 화면에서 가려지면 답장을 하나씩 그려도 볼 사람이 없어 알림으로 대신한다. */
    fun onScreenHidden() {
        isScreenShown = false
        intent {
            val replies = flushPendingComments()
            // 반영하는 사이 화면이 다시 보이면 onScreenShown 의 취소가 먼저 실행되어 알림이 남으므로 다시 확인한다.
            if (!isScreenShown) notifyReplies(replyNotifier, replies)
        }
    }

    private fun observeTokenExhausted() = intent {
        tokenUsageRefreshNotifier.isExhausted.collect { exhausted ->
            reduce {
                state.copy(
                    isTokenExhausted = exhausted,
                    input = if (exhausted) "" else state.input,
                )
            }
        }
    }

    private fun loadMessages(conversationId: Long) = intent {
        reduce { state.copy(conversationId = conversationId, isLoading = true) }

        val pending = session.consumePendingReveal(conversationId)
        if (pending != null) {
            reduce {
                state.copy(
                    isLoading = false,
                    conversationCreatedAt = pending.createdAt,
                    messages = listOf(pending.sent.message),
                    pendingComments = pending.sent.comments,
                )
            }
            launchCommentReveal()
            postSideEffect(ChatRoomSideEffect.NewConversationOpened)
            return@intent
        }

        when (val result = session.restore(conversationId)) {
            is AppResult.Success ->
                reduce {
                    state.copy(
                        isLoading = false,
                        conversationCreatedAt = result.data.conversation.createdAt,
                        messages = result.data.messages,
                        pendingComments = emptyList(),
                    )
                }
            is AppResult.Failure -> {
                reduce { state.copy(isLoading = false) }
                postSideEffect(ChatRoomSideEffect.ShowToast(LOAD_FAILED))
            }
        }
    }

    fun onInputChange(text: String) = blockingIntent {
        reduce { state.copy(input = text.takeWithinMessageLimit()) }
    }

    fun onReplyTargetSelect(message: Message) = intent {
        val character = (message.sender as? MessageSender.Character)?.character ?: return@intent
        reduce {
            state.copy(
                replyTarget = ReplyTarget(
                    messageId = message.id,
                    characterName = character.displayName,
                    content = message.content,
                ),
            )
        }
    }

    fun onReplyTargetClear() = intent {
        reduce { state.copy(replyTarget = null) }
    }

    fun onTokenUsageToggle() = intent {
        var opened = false
        var needsFetch = false
        reduce {
            opened = !state.isTokenUsagePopupExpanded
            needsFetch = opened && state.tokenUsagePercent == null
            state.copy(isTokenUsagePopupExpanded = opened)
        }
        if (needsFetch) refreshTokenUsage()
    }

    /** 팝업을 열린 상태로 남기지 않고 닫는다. 상점으로 이동한 뒤 대화방에 돌아왔을 때 팝업이 다시 보이지 않게 한다. */
    fun onTokenUsagePopupDismiss() = intent {
        reduce { state.copy(isTokenUsagePopupExpanded = false) }
    }

    fun onTokenUsageRetry() = intent {
        refreshTokenUsage()
    }

    /**
     * 사용자가 직접 요청한 조회(팝업 열기·재시도)는 실패를 그대로 반영해야 재시도 UI가 뜬다.
     * [onSend]의 백그라운드 갱신처럼 조용히 이전 값을 유지하는 fallback을 여기선 쓰지 않는다.
     * 팝업이 조회 중임을 알 수 있도록 요청 전후로 isTokenUsageLoading을 함께 반영한다.
     */
    private suspend fun ChatRoomSyntax.refreshTokenUsage() {
        reduce { state.copy(isTokenUsageLoading = true) }
        val percent = fetchTokenUsagePercent()
        reduce { state.copy(tokenUsagePercent = percent, isTokenUsageLoading = false) }
    }

    /**
     * [onSend] 성공 직후의 백그라운드 갱신. 메시지를 반영하는 reduce와 분리된 별도 인텐트로
     * 띄워, 사용량 조회가 느려도 이미 도착한 메시지 표시가 지연되지 않게 한다. 실패 시엔
     * 이전 값을 조용히 유지한다.
     */
    private fun refreshTokenUsageInBackground() {
        intent {
            val usagePercent = fetchTokenUsagePercent()
            reduce { state.copy(tokenUsagePercent = usagePercent ?: state.tokenUsagePercent) }
        }
    }

    /**
     * 조회 실패는 채팅 자체를 막을 이유가 없어 화면에는 조용히 null 로만 반영한다.
     */
    private suspend fun fetchTokenUsagePercent(): Int? =
        when (val result = getDailyTokenUsageUseCase()) {
            is AppResult.Success -> {
                result.data.usagePercent
            }
            is AppResult.Failure -> {
                null
            }
        }

    fun onSend() = intent {
        flushPendingComments()

        var pending: PendingSend? = null
        reduce {
            pending = if (state.canSend) {
                PendingSend(content = state.input, replyToMessageId = state.replyTarget?.messageId)
            } else {
                null
            }
            // 중복 전송만 먼저 막아 둔다. 말풍선은 아래 위험 신호 검사가 끝난 뒤에 그린다.
            if (pending == null) state else state.copy(isSending = true)
        }
        val sending = pending ?: return@intent
        analyticsTracker.track(AnalyticsEvent.CHAT_SEND)
        val localId = localMessageIdCounter.getAndDecrement()

        // 말풍선을 그리기 전에 고정된 메시지 내용으로 위험 신호부터 검사한다. 검사가 끝나기 전엔
        // 화면에 아무것도 그리지 않아, CRITICAL 문구가 잠깐이라도 보이는 일이 없다.
        val detection = detectRiskInText(sending.content)
        if (detection.shouldBlock) {
            reduce { state.copy(isSending = false, riskDetection = detection) }
            analyticsTracker.track(AnalyticsEvent.CHAT_SEND_BLOCKED)
            return@intent
        }

        reduce {
            state.copy(
                // 검사하는 동안 사용자가 새로 타이핑했다면 입력칸은 덮어쓰지 않는다.
                input = if (state.input == sending.content) "" else state.input,
                messages = state.messages + state.buildOptimisticMessage(sending, localId),
                riskDetection = if (detection.level != RiskLevel.NONE) detection else state.riskDetection,
            )
        }

        awaitSendResult(sending, localId)
    }

    private fun ChatRoomState.buildOptimisticMessage(sending: PendingSend, localId: Long): Message = Message(
        id = localId,
        conversationId = conversationId ?: UNASSIGNED_CONVERSATION_ID,
        sender = MessageSender.User,
        content = sending.content,
        repliesToMessageId = sending.replyToMessageId,
        createdTime = formatKoreanTime(LocalDateTime.now()),
    )

    /**
     * 전송 직전 상태로 되돌린다. 먼저 그려 둔 말풍선을 지우고 보낸 내용을 입력칸에 복구한다. 그 사이
     * 사용자가 새로 타이핑했다면 입력칸은 덮어쓰지 않는다. 답장 대상은 성공할 때만 지우므로 그대로 남는다.
     */
    private fun ChatRoomState.revertOptimisticSend(sending: PendingSend, localId: Long): ChatRoomState = copy(
        isSending = false,
        messages = messages.filterNot { it.id == localId },
        input = input.ifEmpty { sending.content },
    )

    /**
     * 먼저 그려 둔 말풍선([localId])에 전송 결과를 반영한다. 성공하면 서버 메시지로 바꾸고,
     * 실패하면 전송 직전 상태로 되돌린다.
     */
    private suspend fun ChatRoomSyntax.awaitSendResult(sending: PendingSend, localId: Long) {
        val result = session.send(
            conversationId = state.conversationId,
            content = sending.content,
            replyToMessageId = sending.replyToMessageId,
        )

        when (result) {
            is AppResult.Success -> {
                val sent = result.data
                tokenUsageRefreshNotifier.requestRefresh()
                reduce {
                    state.copy(
                        isSending = false,
                        conversationId = sent.message.conversationId,
                        messages = state.messages.map { if (it.id == localId) sent.message else it },
                        localKeyByMessageId = state.localKeyByMessageId + (sent.message.id to localId),
                        pendingComments = sent.comments,
                        replyTarget = state.replyTarget.takeIf { it?.messageId != sending.replyToMessageId },
                    )
                }
                launchCommentReveal()
                sent.commentStatus.toSideEffect()?.let { postSideEffect(it) }
                session.finishSend()
                refreshTokenUsageInBackground()
            }
            is AppResult.Failure -> {
                reduce { state.revertOptimisticSend(sending, localId) }
                analyticsTracker.track(AnalyticsEvent.CHAT_SEND_FAIL)
                postSideEffect(ChatRoomSideEffect.ShowToast(SEND_FAILED))
            }
        }
    }

    fun onEndRequest() = intent {
        // 검사와 전환을 한 reduce 안에서 처리해야 연타로 두 번 시작되지 않는다.
        // 전이 여부는 단계 값이 아니라 별도 플래그로 든다. 이미 CreatingCard 인 상태에서 또 시작되는 걸 막는다.
        var startCardCreation = false
        var confirming = false
        reduce {
            startCardCreation = state.canEnd && state.endFlow == EndFlow.CardFailedRetryable
            confirming = state.canEnd && !startCardCreation
            when {
                !state.canEnd -> state
                // 이미 종료된 뒤 카드만 실패한 경우라 다시 물어볼 게 없다.
                startCardCreation -> state.copy(endFlow = EndFlow.CreatingCard)
                else -> state.copy(endFlow = EndFlow.Confirming)
            }
        }
        if (confirming) analyticsTracker.track(AnalyticsEvent.CHAT_END_REQUEST)
        if (startCardCreation) runCardCreation()
    }

    fun onEndCancel() = intent {
        val cancelled = moveEndFlow { if (it == EndFlow.Confirming) EndFlow.NotStarted else null }
        if (cancelled != null) analyticsTracker.track(AnalyticsEvent.CHAT_END_CANCEL)
    }

    fun onEndConfirm() = intent {
        var accepted = false
        reduce {
            accepted = state.endFlow == EndFlow.Confirming && state.endPreconditionsMet
            when {
                accepted -> state.copy(endFlow = EndFlow.Ending)
                state.endFlow == EndFlow.Confirming -> state.copy(endFlow = EndFlow.NotStarted)
                else -> state
            }
        }
        if (!accepted) return@intent
        analyticsTracker.track(AnalyticsEvent.CHAT_END_CONFIRM)

        // 카드를 만드는 동안 댓글이 하나씩 튀어나오면 어색하다.
        flushPendingComments()

        val ended = session.end(requireNotNull(state.conversationId))
        if (ended is AppResult.Failure) {
            reduce { state.copy(endFlow = EndFlow.NotStarted) }
            postSideEffect(ChatRoomSideEffect.ShowToast(END_FAILED))
            return@intent
        }

        runCardCreation()
    }

    fun onRiskDialogDismiss() = intent {
        reduce { state.copy(riskDetection = null) }
    }

    fun onCardFoldTap() = intent {
        val folded = moveEndFlow { current ->
            val ready = current as? EndFlow.CardReady
            ready?.foldStage?.next?.let { ready.copy(foldStage = it) }
        }
        folded?.let {
            analyticsTracker.track(
                AnalyticsEvent.CARD_FOLD_STEP,
                mapOf(AnalyticsProperty.STAGE to it.foldStage.analyticsValue),
            )
        }
    }

    fun onCardSetAside() = intent {
        val setAside = moveEndFlow { current ->
            (current as? EndFlow.CardReady)?.let { EndFlow.CardSetAside(it.card, it.foldStage) }
        }
        if (setAside != null) analyticsTracker.track(AnalyticsEvent.CARD_SET_ASIDE)
    }

    fun onCardReopen() = intent {
        val reopened = moveEndFlow { current ->
            (current as? EndFlow.CardSetAside)?.let { EndFlow.CardReady(it.card, it.foldStage) }
        }
        if (reopened != null) analyticsTracker.track(AnalyticsEvent.CARD_REOPEN)
    }

    private suspend fun ChatRoomSyntax.runCardCreation() {
        reduce { state.copy(endFlow = EndFlow.CreatingCard) }

        val result = session.createCard(requireNotNull(state.conversationId), state.messages)
        val next = when (result) {
            is AppResult.Success -> EndFlow.CardReady(result.data)
            is AppResult.Failure ->
                if (result.throwable is CardNotRetryableException) {
                    EndFlow.CardFailedFinal
                } else {
                    EndFlow.CardFailedRetryable
                }
        }
        reduce { state.copy(endFlow = next) }
        when (result) {
            is AppResult.Success -> analyticsTracker.track(AnalyticsEvent.CARD_CREATE_SUCCESS)
            is AppResult.Failure -> {
                analyticsTracker.track(AnalyticsEvent.CARD_CREATE_FAIL)
                postSideEffect(ChatRoomSideEffect.ShowToast(result.throwable.toCardFailureMessage()))
            }
        }
    }

    private fun Throwable.toCardFailureMessage(): String = when (this) {
        is CardNotRetryableException.AlreadyExists -> CARD_ALREADY_MADE
        is CardNotRetryableException -> CARD_INPUT_MISSING
        else -> CARD_FAILED
    }

    private fun launchCommentReveal() {
        revealJob = intent {
            if (!isScreenShown) {
                val replies = takePendingComments()
                if (!isScreenShown) notifyReplies(replyNotifier, replies)
                return@intent
            }
            while (state.pendingComments.isNotEmpty()) {
                delay(nextCommentRevealGapMillis())
                reduce {
                    val next = state.pendingComments.firstOrNull()
                    if (next == null) {
                        state
                    } else {
                        state.copy(
                            messages = state.messages + next,
                            pendingComments = state.pendingComments.drop(1),
                        )
                    }
                }
            }
        }
    }

    private suspend fun ChatRoomSyntax.flushPendingComments(): List<Message> {
        revealJob?.cancelAndJoin()
        revealJob = null
        return takePendingComments()
    }

    // LIMIT_EXCEEDED는 토큰이 이미 소진됐을 때 나는 신호라, onSend() 성공 분기에서 이미 호출하는
    // requestRefresh()가 트리거하는 tokenUsageRefreshNotifier의 EXHAUSTED 알림
    // (observeTokenUsageAlerts 참고)이 대신 안내한다 — 토스트를 따로 띄우지 않는다.
    private fun CommentGenerationStatus.toSideEffect(): ChatRoomSideEffect? = when (this) {
        CommentGenerationStatus.DONE, CommentGenerationStatus.LIMIT_EXCEEDED -> null
        CommentGenerationStatus.FAILED -> ChatRoomSideEffect.ShowToast("답장을 받지 못했어요. 잠시 후 다시 보내볼까요?")
    }

    private data class PendingSend(
        val content: String,
        val replyToMessageId: Long?,
    )

    private companion object {
        // 첫 메시지 전송이 성공하기 전까지 임시 말풍선에 넣어 둘 conversationId.
        const val UNASSIGNED_CONVERSATION_ID = -1L
        const val LOAD_FAILED = "대화를 불러오지 못했어요"
        const val SEND_FAILED = "메시지를 보내지 못했어요"
        const val END_FAILED = "대화를 끝내지 못했어요"
        const val CARD_FAILED = "카드를 만들지 못했어요. 다시 시도해 주세요."
        const val CARD_ALREADY_MADE = "이 대화의 카드는 이미 만들어졌어요"
        const val CARD_INPUT_MISSING = "카드를 만들 내용이 부족해요"
    }
}

// reduce 는 다른 intent 와 동시에 상태를 바꾸면 람다를 다시 실행하므로, 실제로 반영된 실행이 고른 값을 반환한다.
private suspend fun <T : EndFlow> ChatRoomSyntax.moveEndFlow(next: (EndFlow) -> T?): T? {
    var moved: T? = null
    reduce {
        moved = next(state.endFlow)
        moved?.let { state.copy(endFlow = it) } ?: state
    }
    return moved
}

// reduce 가 다시 실행될 수 있으므로 실제로 반영된 실행이 옮긴 답장을 반환한다.
private suspend fun ChatRoomSyntax.takePendingComments(): List<Message> {
    var taken = emptyList<Message>()
    reduce {
        taken = state.pendingComments
        if (taken.isEmpty()) {
            state
        } else {
            state.copy(
                messages = state.messages + taken,
                pendingComments = emptyList(),
            )
        }
    }
    return taken
}

private fun ChatRoomSyntax.notifyReplies(notifier: ReplyNotifier, replies: List<Message>) {
    val conversationId = state.conversationId ?: return
    if (replies.isNotEmpty()) notifier.notify(conversationId, replies)
}
