package com.gamss.android.feature.chat

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.orbitmvi.orbit.test.Item
import org.orbitmvi.orbit.test.OrbitTestContext
import org.orbitmvi.orbit.test.test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatRoomReplyNotifyTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun 답장을_하나씩_그리는_중_대화방이_가려지면_남은_답장을_모두_반영하고_알린다() = runTest {
        val notifier = RecordingReplyNotifier()
        val viewModel = chatRoomViewModel(
            conversationRepository = FakeConversationRepository(commentCount = 3),
            replyNotifier = notifier,
        )

        viewModel.test(this) {
            enterRoomAndSend()
            awaitStateMatching { it.pendingComments.size == 3 }

            containerHost.onScreenHidden()

            val flushed = awaitStateMatching { it.pendingComments.isEmpty() }
            assertEquals(ALL_COMMENT_IDS, flushed.messages.drop(1).map { it.id })
            assertEquals(listOf(ROOM_ID to ALL_COMMENT_IDS), notifier.notifiedIds())

            cancelAndIgnoreRemainingItems()
        }
    }

    @Test
    fun 대화방이_가려진_뒤_응답을_받으면_하나씩_그리지_않고_바로_반영하고_알린다() = runTest {
        val sendGate = CompletableDeferred<Unit>()
        val notifier = RecordingReplyNotifier()
        val viewModel = chatRoomViewModel(
            conversationRepository = FakeConversationRepository(commentCount = 3, sendGate = sendGate),
            replyNotifier = notifier,
        )

        viewModel.test(this) {
            enterRoomAndSend()
            awaitStateMatching { it.isSending && it.messages.isNotEmpty() }

            containerHost.onScreenHidden()
            sendGate.complete(Unit)

            val afterResponse = awaitStateMatching { it.messages.size == 4 }
            assertTrue(afterResponse.pendingComments.isEmpty())
            assertEquals(listOf(ROOM_ID to ALL_COMMENT_IDS), notifier.notifiedIds())

            cancelAndIgnoreRemainingItems()
        }
    }

    @Test
    fun 대화방이_보이는_동안_답장을_모두_그리면_알리지_않는다() = runTest {
        val notifier = RecordingReplyNotifier()
        val viewModel = chatRoomViewModel(
            conversationRepository = FakeConversationRepository(commentCount = 2),
            replyNotifier = notifier,
        )

        viewModel.test(this) {
            enterRoomAndSend()
            awaitStateMatching { it.pendingComments.size == 2 }
            awaitStateMatching { it.pendingComments.isEmpty() && it.messages.size == 3 }

            assertTrue(notifier.notified.isEmpty())

            cancelAndIgnoreRemainingItems()
        }
    }

    @Test
    fun 남은_답장이_없을_때_대화방이_가려지면_알리지_않는다() = runTest {
        val testScope = this
        val notifier = RecordingReplyNotifier()
        val viewModel = chatRoomViewModel(replyNotifier = notifier)

        viewModel.test(this) {
            containerHost.start(ROOM_ID)
            awaitStateMatching { !it.isLoading && it.conversationId == ROOM_ID }

            containerHost.onScreenHidden()
            testScope.runCurrent()

            assertTrue(notifier.notified.isEmpty())

            cancelAndIgnoreRemainingItems()
        }
    }

    @Test
    fun 가려진_뒤_남은_답장을_반영하기_전에_다시_보이면_알리지_않는다() = runTest {
        val notifier = RecordingReplyNotifier()
        val viewModel = chatRoomViewModel(
            conversationRepository = FakeConversationRepository(commentCount = 3),
            replyNotifier = notifier,
        )

        viewModel.test(this) {
            enterRoomAndSend()
            awaitStateMatching { it.pendingComments.size == 3 }

            containerHost.onScreenHidden()
            containerHost.onScreenShown(ROOM_ID)

            awaitStateMatching { it.pendingComments.isEmpty() }
            assertTrue(notifier.notified.isEmpty())

            cancelAndIgnoreRemainingItems()
        }
    }

    @Test
    fun 채팅방이_다시_보이면_그_방의_답장_알림을_지운다() = runTest {
        val notifier = RecordingReplyNotifier()
        val viewModel = chatRoomViewModel(replyNotifier = notifier)

        viewModel.test(this) {
            containerHost.onScreenShown(ROOM_ID)

            assertEquals(listOf(ROOM_ID), notifier.cancelled)

            cancelAndIgnoreRemainingItems()
        }
    }

    private suspend fun OrbitTestContext<ChatRoomState, ChatRoomSideEffect, ChatRoomViewModel>.enterRoomAndSend() {
        containerHost.start(ROOM_ID)
        awaitStateMatching { !it.isLoading && it.conversationId == ROOM_ID }
        containerHost.onInputChange(INPUT)
        awaitStateMatching { it.input == INPUT }
        containerHost.onSend()
    }

    private suspend fun OrbitTestContext<ChatRoomState, ChatRoomSideEffect, ChatRoomViewModel>.awaitStateMatching(
        predicate: (ChatRoomState) -> Boolean,
    ): ChatRoomState {
        while (true) {
            val item = awaitItem()
            if (item is Item.StateItem && predicate(item.value)) return item.value
        }
    }

    private fun RecordingReplyNotifier.notifiedIds() =
        notified.map { (roomId, replies) -> roomId to replies.map { it.id } }

    private companion object {
        val ALL_COMMENT_IDS = listOf(COMMENT_ID_BASE + 0, COMMENT_ID_BASE + 1, COMMENT_ID_BASE + 2)
    }
}
