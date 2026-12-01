package com.gamss.android.data.di

import com.gamss.android.data.remote.game.GameRecordService
import com.gamss.android.data.repository.ClickerScoreRepositoryImpl
import com.gamss.android.domain.game.ClickerScoreRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class GameModule {

    @Binds
    abstract fun bindClickerScoreRepository(
        clickerScoreRepositoryImpl: ClickerScoreRepositoryImpl,
    ): ClickerScoreRepository

    companion object {
        @Provides
        @Singleton
        fun provideGameRecordService(retrofit: Retrofit): GameRecordService =
            retrofit.create(GameRecordService::class.java)
    }
}
