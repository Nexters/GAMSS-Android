package com.gamss.android.app.push

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.gamss.android.app.MainActivity
import com.gamss.android.app.R
import com.gamss.android.domain.auth.AuthRepository
import com.gamss.android.domain.auth.SessionState
import com.gamss.android.domain.conversation.Message
import com.gamss.android.domain.conversation.MessageSender
import com.gamss.android.domain.push.NotificationPermissionChecker
import com.gamss.android.domain.push.ReplyNotifier
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "ReplyNotificationPoster"

// 게시한 답장 알림을 찾는 키라서 바꾸면 업데이트 전에 띄운 알림을 지우지 못한다.
private const val NOTIFICATION_TAG = "reply"

@Singleton
class ReplyNotificationPoster @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notificationPermissionChecker: NotificationPermissionChecker,
    private val authRepository: AuthRepository,
) : ReplyNotifier {

    // 메인 스레드가 아닌 곳에서도 읽으므로 currentState 대신 스레드 안전한 currentStateFlow 를 읽는다.
    override val isAppInForeground: Boolean
        get() = ProcessLifecycleOwner.get().lifecycle.currentStateFlow.value.isAtLeast(Lifecycle.State.STARTED)

    // 권한 확인이 모듈 경계 너머에 있어 lint 가 추적하지 못한다.
    @SuppressLint("MissingPermission")
    @Suppress("TooGenericExceptionCaught")
    override fun notify(conversationId: Long, replies: List<Message>) {
        val first = replies.firstOrNull() ?: return
        // 로그아웃 때 지운 뒤에도 닫히는 대화방이 답장을 넘길 수 있어, 다음 사용자에게 이전 계정의 답장이 보이지 않게 막는다.
        val isSignedIn = authRepository.sessionState.value == SessionState.Authenticated
        if (!isSignedIn || !notificationPermissionChecker.isGranted()) return

        try {
            val channelId = context.getString(R.string.reply_notification_channel_id)
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_reply)
                .setContentTitle(titleOf(replies))
                .setContentText(first.content)
                // 감정 기록이 담긴 답장이라 기기 설정과 무관하게 잠금화면에는 알림을 띄우지 않는다.
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setAutoCancel(true)
                .setContentIntent(contentIntentFor(conversationId))
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_TAG, conversationId.toInt(), notification)
        } catch (e: Exception) {
            Log.w(TAG, "failed to show reply notification", e)
        }
    }

    override fun cancel(conversationId: Long) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_TAG, conversationId.toInt())
    }

    // FCM 알림은 답장과 무관하므로 남기고, 답장 tag 로 게시한 알림만 지운다.
    override fun cancelAll() {
        val manager = NotificationManagerCompat.from(context)
        manager.activeNotifications
            .filter { it.tag == NOTIFICATION_TAG }
            .forEach { manager.cancel(NOTIFICATION_TAG, it.id) }
    }

    private fun titleOf(replies: List<Message>): String {
        val names = replies.mapNotNull { (it.sender as? MessageSender.Character)?.character?.displayName }.distinct()
        val firstName = names.firstOrNull() ?: return context.getString(R.string.reply_notification_public_title)
        return if (names.size == 1) {
            firstName
        } else {
            context.getString(R.string.reply_notification_title_multiple, firstName, names.size - 1)
        }
    }

    // requestCode 를 대화방마다 다르게 둬야 extra 만 다른 PendingIntent 가 서로를 대체하지 않는다.
    private fun contentIntentFor(conversationId: Long): PendingIntent = PendingIntent.getActivity(
        context,
        conversationId.toInt(),
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_CONVERSATION_ID, conversationId)
            .setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
