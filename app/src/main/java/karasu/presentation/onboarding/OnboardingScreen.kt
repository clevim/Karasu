package karasu.presentation.onboarding

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import karasu.presentation.theme.LocalInkStyle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import eu.kanade.tachiyomi.R
import karasu.i18n.MR
import karasu.util.lang.getString
import dev.icerock.moko.resources.compose.stringResource
import soup.compose.material.motion.animation.materialSharedAxisX
import soup.compose.material.motion.animation.rememberSlideDistance
import karasu.presentation.onboarding.steps.PermissionStep
import karasu.presentation.onboarding.steps.StorageStep
import karasu.presentation.onboarding.steps.ThemeStep
import karasu.presentation.component.ink.KarasuLogo
import karasu.presentation.theme.Size

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit = {}
) {
    val slideDistance = rememberSlideDistance()

    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    val steps = remember {
        listOf(
            ThemeStep(),
            StorageStep(),
            PermissionStep(),
        )
    }
    val isLastStep = currentStep == steps.lastIndex

    BackHandler(enabled = currentStep != 0, onBack = { currentStep-- })

    InfoScreen(
        icon = {
            KarasuLogo(
                size = Size.huge * 2,
                modifier = Modifier.padding(bottom = Size.small),
            )
        },
        headingText = stringResource(MR.strings.onboarding_heading),
        subtitleText = stringResource(MR.strings.onboarding_description),
        tint = MaterialTheme.colorScheme.primary,
        acceptText = stringResource(
            if (isLastStep)
                MR.strings.onboarding_finish
            else {
                MR.strings.next
            }
        ),
        canAccept = steps[currentStep].isComplete,
        onAcceptClick = {
            if (isLastStep) {
                onComplete()
            } else {
                currentStep++
            }
        },
    ) {
        Box(
            modifier = Modifier
                .padding(vertical = Size.small)
                .clip(if (LocalInkStyle.current) RoundedCornerShape(16.dp) else MaterialTheme.shapes.small)
                .fillMaxSize()
                .background(if (LocalInkStyle.current) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    materialSharedAxisX(
                        forward = targetState > initialState,
                        slideDistance = slideDistance,
                    )
                },
                label = "stepContent",
            ) { step ->
                steps[step].Content()
            }
        }
    }
}
