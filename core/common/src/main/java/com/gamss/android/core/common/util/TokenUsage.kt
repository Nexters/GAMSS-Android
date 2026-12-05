package com.gamss.android.core.common.util

import kotlin.math.roundToInt

/**
 * 무료 한도 소진 후 유료 토큰으로 넘어간 사용량까지 하나의 막대에 이어서 보여주기 위한 퍼센트.
 *
 * [paidBalance]는 오늘 이미 차감된 뒤의 값이라 분모에 그대로 더하면, 유료 토큰을 쓸수록 분모가
 * 같이 줄어 소진 전에 퍼센트가 100%를 넘어버린다. 오늘 유료 지갑에서 빠져나간 몫
 * (`usedTokens - dailyLimit`)을 되돌려 더해 "오늘 기준 총 가용량"을 하루 동안 고정값으로
 * 재구성해야, 완전히 소진되는 시점에 정확히 100%로 맞아떨어진다.
 *
 * @return [dailyLimit] 이 null 이거나 0 이하면 null(무제한). 그 외엔 0~100 사이로 clamp 된 퍼센트.
 */
fun calculateCombinedTokenUsagePercent(usedTokens: Long, dailyLimit: Long?, paidBalance: Long?): Int? {
    if (dailyLimit == null || dailyLimit <= 0) return null

    val paidUsedToday = (usedTokens - dailyLimit).coerceAtLeast(0)
    val totalCapacity = (dailyLimit + paidUsedToday + (paidBalance ?: 0)).coerceAtLeast(dailyLimit)

    val percent = (usedTokens.toDouble() / totalCapacity.toDouble() * PERCENT_SCALE).roundToInt()
    return percent.coerceIn(0, 100)
}

/**
 * 무료 토큰만 따로 봤을 때의 사용 퍼센트. 유료로 넘어간 뒤에도 무료 막대는 100%로 고정해서 보여준다.
 *
 * @return [dailyLimit] 이 null 이거나 0 이하면 null(무제한).
 */
fun calculateFreeTokenUsagePercent(usedTokens: Long, dailyLimit: Long?): Int? {
    if (dailyLimit == null || dailyLimit <= 0) return null

    val percent = (usedTokens.coerceAtMost(dailyLimit).toDouble() / dailyLimit.toDouble() * PERCENT_SCALE)
        .roundToInt()
    return percent.coerceIn(0, 100)
}

/**
 * 유료 토큰만 따로 봤을 때의 사용 퍼센트. 오늘 유료 토큰에서 빠져나간 몫([usedTokens] - [dailyLimit])과
 * 남은 잔액([paidBalance])을 더해 "오늘 기준 유료 가용량"을 구하고, 그 중 사용분의 비율을 구한다.
 *
 * [dailyLimit] 이 null이면(무제한 환경) 무료 한도가 소진될 일이 없어 유료로 넘어가는 사용량도
 * 없으므로, `usedTokens`를 유료 사용량으로 떨어뜨리지 않고 0으로 둔다.
 *
 * @return 유료 가용량이 0 이하면(유료 토큰을 쓴 적이 없으면) null.
 */
fun calculatePaidTokenUsagePercent(usedTokens: Long, dailyLimit: Long?, paidBalance: Long?): Int? {
    val paidUsedToday = if (dailyLimit == null) 0L else (usedTokens - dailyLimit).coerceAtLeast(0)
    val paidCapacity = paidUsedToday + (paidBalance ?: 0)
    if (paidCapacity <= 0) return null

    val percent = (paidUsedToday.toDouble() / paidCapacity.toDouble() * PERCENT_SCALE).roundToInt()
    return percent.coerceIn(0, 100)
}

private const val PERCENT_SCALE = 100
