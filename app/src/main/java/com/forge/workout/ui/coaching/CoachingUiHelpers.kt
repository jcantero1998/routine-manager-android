package com.forge.workout.ui.coaching

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.data.coaching.AllowEditCategory
import com.forge.workout.data.coaching.CoachingErrorCode
import com.forge.workout.data.coaching.CoachingException
import com.forge.workout.data.coaching.RelationshipStatus
import com.forge.workout.data.coaching.ShareCategory
import com.forge.workout.ui.i18n.UiText
import com.forge.workout.ui.theme.ForgeThemeTokens

fun CoachingErrorCode.toUiText(): UiText = when (this) {
    CoachingErrorCode.NOT_FOUND -> UiText.Res(R.string.coaching_err_not_found)
    CoachingErrorCode.EXPIRED -> UiText.Res(R.string.coaching_err_expired)
    CoachingErrorCode.EXHAUSTED -> UiText.Res(R.string.coaching_err_exhausted)
    CoachingErrorCode.SELF_INVITATION -> UiText.Res(R.string.coaching_err_self_invitation)
    CoachingErrorCode.UNAUTHORIZED -> UiText.Res(R.string.coaching_err_unauthorized)
    CoachingErrorCode.MISSING_TOKEN -> UiText.Res(R.string.coaching_err_missing_token)
    CoachingErrorCode.FORBIDDEN -> UiText.Res(R.string.coaching_err_forbidden)
    CoachingErrorCode.NETWORK -> UiText.Res(R.string.coaching_err_network)
    CoachingErrorCode.SERVER -> UiText.Res(R.string.coaching_err_server)
    CoachingErrorCode.UNKNOWN -> UiText.Res(R.string.coaching_err_unknown)
}

fun Throwable.toCoachingUiText(): UiText =
    if (this is CoachingException) code.toUiText() else UiText.Res(R.string.coaching_err_unknown)

@Composable
fun ShareCategory.localizedLabel(): String = when (this) {
    ShareCategory.ROUTINES -> stringResource(R.string.coaching_share_routines)
    ShareCategory.EXERCISES -> stringResource(R.string.coaching_share_exercises)
    ShareCategory.MESOCYCLES -> stringResource(R.string.coaching_share_mesocycles)
    ShareCategory.SESSIONS -> stringResource(R.string.coaching_share_sessions)
    ShareCategory.BODYWEIGHT -> stringResource(R.string.coaching_share_bodyweight)
    ShareCategory.MEASUREMENTS -> stringResource(R.string.coaching_share_measurements)
}

@Composable
fun AllowEditCategory.localizedLabel(): String = when (this) {
    AllowEditCategory.ROUTINES -> stringResource(R.string.coaching_allow_edit_routines)
    AllowEditCategory.EXERCISES -> stringResource(R.string.coaching_allow_edit_exercises)
    AllowEditCategory.MESOCYCLES -> stringResource(R.string.coaching_allow_edit_mesocycles)
}

@Composable
fun RelationshipStatusBadge(status: RelationshipStatus, modifier: Modifier = Modifier) {
    val c = ForgeThemeTokens.colors
    val (bg, fg, labelRes) = when (status) {
        RelationshipStatus.ACTIVE -> Triple(c.accentTint, c.onAccentTint, R.string.coaching_status_active)
        RelationshipStatus.PAUSED -> Triple(c.surfaceSubtle, c.inkSecondary, R.string.coaching_status_paused)
        RelationshipStatus.PENDING -> Triple(c.surfaceSubtle, c.inkMuted, R.string.coaching_status_pending)
        RelationshipStatus.ENDED -> Triple(c.destructiveTint, c.destructive, R.string.coaching_status_ended)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(percent = 50),
        color = bg,
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
