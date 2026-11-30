package com.gamss.android.core.billing

import com.gamss.android.domain.payment.PaymentState

/**
 * Play 구매 콜백·미처리 구매 복구 조회 결과를 표현한다. Play 어댑터 내부 이벤트라 core:billing에 두고,
 * [PendingPurchaseVerifierImpl]이 이 값을 보고 검증·안내를 판단한다. domain([PaymentState])에는
 * 진단 문구 문자열만 내보낸다.
 */
sealed interface BillingPurchaseOutcome {
    data class Purchased(val purchaseToken: String, val productIds: List<String>) : BillingPurchaseOutcome
    data class Pending(val productIds: List<String>) : BillingPurchaseOutcome
    data object UserCanceled : BillingPurchaseOutcome
    data object AlreadyOwned : BillingPurchaseOutcome
    data class Error(
        val responseCode: Int,
        val message: String,
        val source: BillingErrorSource = BillingErrorSource.PURCHASE_UPDATE,
    ) : BillingPurchaseOutcome
}

enum class BillingErrorSource {
    PURCHASE_UPDATE,
    RESTORE_QUERY,
}
