package com.gamss.android.feature.game.clicker.component

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private const val TICK_MS = 10L
private const val CLEAR_MS = 300L

@Composable
internal fun rememberClickerVibrator(): ClickerVibrator {
    val context = LocalContext.current
    return remember(context) { ClickerVibrator(context) }
}

/** 시스템 터치 진동 설정이 꺼져 있어도 게임 입력에는 진동을 준다. 기기의 진동 세기 설정은 따른다. */
internal class ClickerVibrator(context: Context) {
    // 진동 서비스가 없는 기기에서도 화면이 열리도록 null 을 허용한다.
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        context.getSystemService(Vibrator::class.java)
    }

    fun tick() {
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        } else {
            VibrationEffect.createOneShot(TICK_MS, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        vibrator?.vibrate(effect)
    }

    fun clear() {
        vibrator?.vibrate(VibrationEffect.createOneShot(CLEAR_MS, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
