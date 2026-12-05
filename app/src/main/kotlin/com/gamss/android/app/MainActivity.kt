package com.gamss.android.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.gamss.android.app.navigation.GamssRootNavHost
import com.gamss.android.core.billing.BillingProduct
import com.gamss.android.core.billing.BillingRepository
import com.gamss.android.core.designsystem.theme.GamssTheme
import com.gamss.android.core.ui.share.clearStaleInstagramStoryShareCache
import com.gamss.android.domain.payment.BillingFlowLauncher
import com.gamss.android.domain.payment.StoreProduct
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity(), BillingFlowLauncher {

    @Inject lateinit var billing: BillingRepository

    override fun launchBillingFlow(product: StoreProduct, accountToken: String) =
        if (isFinishing || isDestroyed || product !is BillingProduct) {
            null
        } else {
            billing.launchPurchaseFlow(this, product, accountToken)
        }

    private val conversationToOpen = MutableStateFlow<Long?>(null)

    override fun attachBaseContext(newBase: Context) {
        applyOverrideConfiguration(
            Configuration().apply {
                fontScale = 0f
                uiMode = Configuration.UI_MODE_NIGHT_NO
            },
        )
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // keepOnScreenCondition 으로 세션을 기다리지 않는다. 첫 프레임 draw 를 막아 TTID 에
        // 복원 대기가 그대로 들어가고, 토큰 재발급이 네트워크를 타면 정지한 화면이 된다.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // 재생성 때는 이미 처리한 알림 intent 가 그대로 남아 있으므로 최초 생성에서만 읽는다.
        if (savedInstanceState == null) readConversationToOpen(intent)
        // light 는 다크 고정이 아니라 대비 스크림을 끄는 선택이다. auto 로 두면 시스템이
        // 내비게이션 바에 흰 스크림을 깔아 종이 배경이 끊긴다.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK),
        )
        setContent {
            val toOpen by conversationToOpen.collectAsState()
            GamssTheme {
                GamssRootNavHost(
                    conversationToOpen = toOpen,
                    onConversationOpened = { conversationToOpen.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readConversationToOpen(intent)
    }

    private fun readConversationToOpen(intent: Intent) {
        // 알림으로 만든 task 를 최근 앱 목록에서 다시 열면 같은 intent 가 다시 전달된다.
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
        intent.getLongExtra(EXTRA_CONVERSATION_ID, NO_CONVERSATION)
            .takeIf { it != NO_CONVERSATION }
            ?.let { conversationToOpen.value = it }
    }

    // 인스타그램에서 돌아와 화면이 다시 보일 때마다 지운다. 최초 실행 때도 onCreate 직후
    // onResume 이 불려서 앱 시작 시점 정리도 그대로 진행됨.
    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) { clearStaleInstagramStoryShareCache() }
    }

    companion object {
        const val EXTRA_CONVERSATION_ID = "conversation_id"
        private const val NO_CONVERSATION = -1L
    }
}
