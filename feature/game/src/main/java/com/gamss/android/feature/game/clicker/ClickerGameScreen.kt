package com.gamss.android.feature.game.clicker

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gamss.android.core.designsystem.theme.GamssTheme
import com.gamss.android.core.designsystem.topnavigation.GamssTopNavigation
import com.gamss.android.core.designsystem.topnavigation.GamssTopNavigationContent
import com.gamss.android.domain.game.ClickerScoreRecord
import com.gamss.android.feature.game.R
import com.gamss.android.feature.game.clicker.component.ClickerCountdownOverlay
import com.gamss.android.feature.game.clicker.component.ClickerGaugeNote
import com.gamss.android.feature.game.clicker.component.ClickerGaugeNoteSize
import com.gamss.android.feature.game.clicker.component.ClickerKeyCap
import com.gamss.android.feature.game.clicker.component.ClickerScoreBoard
import com.gamss.android.feature.game.clicker.component.ClickerScoreDialog
import com.gamss.android.feature.game.clicker.component.rememberClickerKeySound
import com.gamss.android.feature.game.clicker.component.rememberClickerVibrator
import org.orbitmvi.orbit.compose.collectAsState
import kotlin.math.PI
import kotlin.math.sin

private const val KEY_COUNT = 2

@Composable
fun ClickerGameScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ClickerGameViewModel = hiltViewModel(),
) {
    val game = rememberClickerGameController()
    val scoreState by viewModel.collectAsState()
    val keySound = rememberClickerKeySound()
    val vibrator = rememberClickerVibrator()

    LaunchedEffect(game.isFinished) {
        if (!game.isFinished) game.runClock(onFinished = viewModel::onGameFinished)
    }

    ClickerGameContent(
        game = game,
        topScores = scoreState.topScores,
        onBackClick = onBackClick,
        // 소리와 진동은 점수에 반영된 입력에만 낸다.
        onKeyPress = {
            if (game.tap(onFinished = viewModel::onGameFinished)) {
                keySound.play()
                if (game.isCleared) vibrator.clear() else vibrator.tick()
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun ClickerGameContent(
    game: ClickerGameController,
    topScores: List<ClickerScoreRecord>,
    onBackClick: () -> Unit,
    onKeyPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Activity 를 다시 만들어도 끝난 연출을 처음부터 다시 재생하지 않도록 진행 값을 저장한다.
    val celebration = rememberSaveable(game.isCleared, saver = CelebrationSaver) { Animatable(0f) }
    LaunchedEffect(celebration) {
        if (game.isCleared) {
            val remainingMs = CELEBRATION_MS - celebration.value.toInt()
            celebration.animateTo(CELEBRATION_MS.toFloat(), tween(remainingMs, easing = LinearEasing))
        }
    }
    val celebrationMs = { celebration.value.toInt() }
    val showScoreDialog by remember(celebration) {
        derivedStateOf { game.isFinished && (!game.isCleared || celebrationMs() >= CELEBRATION_MS) }
    }
    val displayedScore by remember(celebration) { derivedStateOf { game.state.displayedScore(celebrationMs()) } }
    val clearBonusShown by remember(celebration) { derivedStateOf { isClearBonusShown(celebrationMs()) } }
    val timeBonusShown by remember(celebration) { derivedStateOf { isTimeBonusShown(celebrationMs()) } }
    Box(modifier = modifier.fillMaxSize()) {
        // 팝업이 떠 있으면 TalkBack 포커스가 뒤의 게임 화면으로 넘어가지 않게 한다.
        ClickerGamePlayArea(
            game = game,
            displayedScore = { displayedScore },
            noteMotion = { noteMotionProgress(celebrationMs()) },
            // 팝업 뒤로 비쳐 보이지 않도록 팝업이 뜨면 보너스 문구를 숨긴다.
            clearBonus = { if (clearBonusShown && !showScoreDialog) CLEAR_BONUS else null },
            timeBonus = { if (timeBonusShown && !showScoreDialog) game.state.timeBonus else null },
            onBackClick = onBackClick,
            onKeyPress = onKeyPress,
            modifier = if (showScoreDialog) Modifier.clearAndSetSemantics {} else Modifier,
        )
        game.countdownSecond?.let { second -> ClickerCountdownOverlay(second = second) }
        if (showScoreDialog) {
            ClickerScoreDialog(topScores = topScores, onReplayClick = game::replay, onExitClick = onBackClick)
        }
    }
}

/** 자주 바뀌는 값은 람다로 넘겨 실제로 쓰는 곳에서만 읽는다. */
@Composable
private fun ClickerGamePlayArea(
    game: ClickerGameController,
    displayedScore: () -> Int,
    noteMotion: () -> Float,
    clearBonus: () -> Int?,
    timeBonus: () -> Int?,
    onBackClick: () -> Unit,
    onKeyPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GamssTopNavigation(
            content = GamssTopNavigationContent.None,
            backgroundColor = Color.Transparent,
            showLeftIcon = true,
            leftIconContentDescription = stringResource(R.string.game_clicker_back_description),
            onLeftIconClick = onBackClick,
        )
        ClickerScoreBoard(
            remainingTenths = { game.remainingTenths },
            score = displayedScore,
            finalScore = { game.score },
            onReplayClick = game::replay,
            modifier = Modifier.padding(top = ScoreBoardTopPadding),
        )
        GaugeArea(
            gauge = { game.gauge },
            gaugeProgress = { game.gaugeProgress },
            noteMotion = noteMotion,
            clearBonus = clearBonus,
            timeBonus = timeBonus,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        KeyRow(
            onKeyPress = onKeyPress,
            modifier = Modifier.padding(top = KeyRowTopPadding, bottom = KeyRowBottomPadding),
        )
    }
}

/** 시안보다 좁거나 낮은 화면에서는 메모지를 통째로 줄인다. 넓은 화면에서 키우면 손그림이 뭉개진다. */
@Composable
private fun GaugeArea(
    gauge: () -> Float,
    gaugeProgress: () -> Float,
    noteMotion: () -> Float,
    clearBonus: () -> Int?,
    timeBonus: () -> Int?,
    modifier: Modifier = Modifier,
) {
    val progress = gaugeProgress()
    BoxWithConstraints(
        modifier = modifier.semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
        },
        contentAlignment = Alignment.BottomCenter,
    ) {
        val scale = minOf(
            1f,
            maxWidth / (ClickerGaugeNoteSize.width + GaugeNoteHorizontalMargin * 2),
            maxHeight / ClickerGaugeNoteSize.height,
        )
        Box(
            modifier = Modifier
                .size(ClickerGaugeNoteSize * scale)
                .graphicsLayer {
                    val motion = noteMotion()
                    val bounce = 1f + CELEBRATION_BOUNCE * sin(PI.toFloat() * motion)
                    scaleX = bounce
                    scaleY = bounce
                    rotationZ = CELEBRATION_WOBBLE_DEGREES * sin(CELEBRATION_WOBBLE_TURNS * PI.toFloat() * motion) *
                        (1f - motion)
                },
        ) {
            ClickerGaugeNote(
                gauge = gauge,
                modifier = Modifier
                    .requiredSize(ClickerGaugeNoteSize)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            )
        }
        BonusLabels(
            clearBonus = clearBonus,
            timeBonus = timeBonus,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = BonusLabelsTopPadding),
        )
    }
}

@Composable
private fun BonusLabels(
    clearBonus: () -> Int?,
    timeBonus: () -> Int?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(BonusLabelGap),
    ) {
        clearBonus()?.let { BonusLabel(text = stringResource(R.string.game_clicker_clear_bonus, it)) }
        timeBonus()?.let { BonusLabel(text = stringResource(R.string.game_clicker_time_bonus, it)) }
    }
}

@Composable
private fun BonusLabel(text: String) {
    Text(
        text = text,
        style = GamssTheme.typography.subtitle4,
        color = GamssTheme.colors.gray900,
    )
}

@Composable
private fun KeyRow(
    onKeyPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyDescription = stringResource(R.string.game_clicker_key_description)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = KeyRowHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(KeyGap, Alignment.CenterHorizontally),
    ) {
        repeat(KEY_COUNT) {
            ClickerKeyCap(
                onPress = onKeyPress,
                contentDescription = keyDescription,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = KeyWidth)
                    .aspectRatio(KEY_ASPECT_RATIO),
            )
        }
    }
}

private val ScoreBoardTopPadding = 30.dp
private val GaugeNoteHorizontalMargin = 18.dp
private val KeyRowTopPadding = 14.dp
private val KeyRowBottomPadding = 42.dp
private val KeyRowHorizontalPadding = 18.dp
private val KeyWidth = 140.dp
private val KeyGap = 32.dp
private val BonusLabelsTopPadding = 8.dp
private val BonusLabelGap = 4.dp
private const val KEY_ASPECT_RATIO = 167f / 179f
private const val CELEBRATION_BOUNCE = 0.12f
private const val CELEBRATION_WOBBLE_DEGREES = 6f
private const val CELEBRATION_WOBBLE_TURNS = 6f
private val CelebrationSaver = Saver<Animatable<Float, AnimationVector1D>, Float>(
    save = { it.value },
    restore = { Animatable(it) },
)

@Composable
private fun ClickerGamePreview(state: ClickerGameState, topScores: List<ClickerScoreRecord> = emptyList()) {
    GamssTheme(darkTheme = false) {
        ClickerGameContent(
            game = ClickerGameController(state),
            topScores = topScores,
            onBackClick = {},
            onKeyPress = {},
        )
    }
}

@Preview(name = "Countdown", showBackground = true, widthDp = 402, heightDp = 874)
@Composable
@Suppress("UnusedPrivateMember")
private fun ClickerGameCountdownPreview() {
    ClickerGamePreview(ClickerGameState())
}

@Preview(name = "Playing", showBackground = true, widthDp = 402, heightDp = 874)
@Composable
@Suppress("UnusedPrivateMember")
private fun ClickerGamePlayingPreview() {
    ClickerGamePreview(ClickerGameState.playing(taps = 150, playedMs = 12_300L))
}

@Preview(name = "Finished", showBackground = true, widthDp = 402, heightDp = 874)
@Composable
@Suppress("UnusedPrivateMember")
private fun ClickerGameFinishedPreview() {
    ClickerGamePreview(
        ClickerGameState.finished(taps = 232),
        topScores = listOf(ClickerScoreRecord(score = 232, playedAtMillis = 1_764_000_000_000L)),
    )
}

@Preview(name = "Small", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
@Suppress("UnusedPrivateMember")
private fun ClickerGameSmallPreview() {
    ClickerGamePreview(ClickerGameState.playing(taps = 80))
}
