package com.gamss.android.feature.setting.token_usage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gamss.android.core.designsystem.component.GamssNetworkErrorContent
import com.gamss.android.core.designsystem.component.TokenUsageProgressBar
import com.gamss.android.core.designsystem.component.gamssSketchyBox
import com.gamss.android.core.designsystem.modifier.noRippleClickableIfNotNull
import com.gamss.android.core.designsystem.theme.GamssTheme
import com.gamss.android.core.designsystem.topnavigation.GamssTopNavigation
import com.gamss.android.feature.setting.R
import org.orbitmvi.orbit.compose.collectAsState
import com.gamss.android.core.designsystem.R as DesignSystemR

@Composable
fun TokenUsageScreen(
    onBackClick: () -> Unit,
    onPurchaseClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TokenUsageViewModel = hiltViewModel(),
) {
    val state by viewModel.collectAsState()

    LaunchedEffect(Unit) { viewModel.loadTokenUsage() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GamssTheme.colors.background),
    ) {
        GamssTopNavigation(
            modifier = Modifier.padding(bottom = GamssTheme.spacing.spacing300),
            title = stringResource(R.string.token_usage_info),
            showLeftIcon = true,
            onLeftIconClick = onBackClick,
        )

        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else if (state.isNetworkError) {
            GamssNetworkErrorContent(
                onRefresh = viewModel::loadTokenUsage,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier.padding(horizontal = GamssTheme.spacing.spacing300),
                verticalArrangement = Arrangement.spacedBy(GamssTheme.spacing.spacing300),
            ) {
                TokenUsageCard(
                    title = stringResource(R.string.token_usage_free_title),
                    usagePercent = state.freeUsagePercent,
                ) {
                    Text(
                        text = stringResource(R.string.token_usage_reset_time),
                        style = GamssTheme.typography.body4Medium,
                        color = GamssTheme.colors.gray400,
                    )
                }
                TokenUsageCard(
                    title = stringResource(R.string.token_usage_paid_title),
                    usagePercent = state.paidUsagePercent,
                ) {
                    Text(
                        modifier = Modifier.noRippleClickableIfNotNull(onPurchaseClick),
                        text = stringResource(R.string.token_usage_purchase_button_label),
                        style = GamssTheme.typography.body4Medium,
                        color = GamssTheme.colors.gray950,
                        textDecoration = TextDecoration.Underline,
                    )
                }
            }
        }
    }
}

@Composable
private fun TokenUsageCard(
    title: String,
    usagePercent: Int?,
    modifier: Modifier = Modifier,
    rightContent: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .gamssSketchyBox(
                artRes = DesignSystemR.drawable.bg_textfield_default,
                background = GamssTheme.colors.white,
            )
            .padding(horizontal = GamssTheme.spacing.spacing300, vertical = CardContentPaddingVertical),
        verticalArrangement = Arrangement.spacedBy(GamssTheme.spacing.spacing150),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = GamssTheme.typography.body3Medium,
                color = GamssTheme.colors.gray950,
            )
            rightContent()
        }

        TokenUsageProgressBar(percent = usagePercent ?: 0)

        Text(
            modifier = Modifier.fillMaxWidth(),
            text = stringResource(R.string.token_usage_percent, usagePercent ?: 0),
            style = GamssTheme.typography.body4Medium,
            color = GamssTheme.colors.gray950,
            textAlign = TextAlign.End,
        )
    }
}

private val CardContentPaddingVertical = 15.dp
