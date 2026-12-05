package com.gamss.android.app.di

import com.gamss.android.app.push.ReplyNotificationPoster
import com.gamss.android.domain.push.ReplyNotifier
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ReplyNotificationModule {

    @Binds
    abstract fun bindReplyNotifier(replyNotificationPoster: ReplyNotificationPoster): ReplyNotifier
}
