package com.gamss.android.domain.push

import com.gamss.android.domain.conversation.Message

interface ReplyNotifier {

    /** 앱 화면이 하나라도 사용자에게 보이는지. 앱 안에서 화면을 옮기는 것과는 무관하고, 백그라운드 전환은 1초 안쪽으로 늦게 반영될 수 있다. */
    val isAppInForeground: Boolean

    fun notify(conversationId: Long, replies: List<Message>)

    fun cancel(conversationId: Long)

    fun cancelAll()
}
