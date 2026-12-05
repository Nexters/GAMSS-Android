package com.gamss.android.feature.setting.token_usage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.gamss.android.core.designsystem.theme.GamssTheme
import com.gamss.android.core.designsystem.topnavigation.GamssTopNavigation
import com.gamss.android.feature.setting.R
import org.orbitmvi.orbit.compose.collectAsState

@Composable
fun TokenUsageScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TokenUsageViewModel = hiltViewModel(),
) {
    val state by viewModel.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GamssTheme.colors.background),
    ) {
        GamssTopNavigation(
            title = stringResource(R.string.token_usage_info),
            showLeftIcon = true,
            onLeftIconClick = onBackClick,
        )
    }
}