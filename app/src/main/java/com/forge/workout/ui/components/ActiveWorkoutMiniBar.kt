package com.forge.workout.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens
import kotlinx.coroutines.delay
import kotlin.math.ceil

@Composable
fun ActiveWorkoutMiniBar(
    sessionDetails: WorkoutSessionWithDetails,
    restState: ActiveRestTimerState,
    onResumeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sessionDetails.session.id, sessionDetails.session.status, restState.isActive) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(500L)
        }
    }

    val c = ForgeThemeTokens.colors
    val netMs = sessionDetails.session.netDurationMs(nowMs)
    val completedSets = sessionDetails.totalCompletedSets
    val totalSets = sessionDetails.totalSets
    val title = sessionDetails.session.routineNameSnapshot.ifBlank { stringResource(R.string.common_empty_workout) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onResumeClick),
        shape = RoundedCornerShape(18.dp),
        color = c.surfaceSheet,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (sessionDetails.session.status == SessionStatus.PAUSED) c.inkMuted else c.accent,
                        ),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val pausedSuffix = if (sessionDetails.session.status == SessionStatus.PAUSED) {
                        stringResource(R.string.minibar_paused_suffix)
                    } else ""
                    val setsSuffix = stringResource(R.string.minibar_sets_progress, completedSets, totalSets)
                    val subtitle = UnitConverter.formatDurationMs(netMs) + pausedSuffix + setsSuffix
                    Text(
                        text = subtitle,
                        style = ForgeNumericStyles.metricSmall,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (restState.isActive) {
                val restSec = if (restState.isExpired(nowMs)) {
                    -(restState.overtimeMs(nowMs) / 1000L).toInt()
                } else {
                    ceil(restState.remainingMs(nowMs) / 1000.0).toInt()
                }
                Surface(
                    shape = RoundedCornerShape(percent = 50),
                    color = if (restSec < 0) c.destructiveTint else c.accentTint,
                    modifier = Modifier.padding(end = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = null,
                            tint = if (restSec < 0) c.destructive else c.accent,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = UnitConverter.formatCountdownSeconds(restSec),
                            style = ForgeNumericStyles.metricSmall,
                            color = if (restSec < 0) c.destructive else c.accent,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(c.accent)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    text = stringResource(R.string.common_resume),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.onAccent,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.minibar_resume_desc),
                    tint = c.onAccent,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
