package com.forge.workout.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.forge.workout.wear.data.WearConnectionState

@Composable
internal fun IdleWatchScreen(
    strings: WearUiStrings,
    connectionState: WearConnectionState,
    restSoundEnabled: Boolean,
    onToggleRestSound: () -> Unit,
    onRefresh: () -> Unit,
) {
    val p = LocalWearPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(p.accentTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.FitnessCenter,
                contentDescription = null,
                tint = p.accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = strings.idleTitle,
            color = p.inkPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (connectionState == WearConnectionState.PHONE_UNREACHABLE) {
                strings.phoneUnreachable
            } else {
                strings.idleSubtitle
            },
            color = p.inkSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(p.surfaceElevated)
                    .border(1.dp, p.border, CircleShape)
                    .clickable(role = Role.Button, onClick = onRefresh)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = p.inkPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = strings.refresh,
                    color = p.inkPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            RestSoundToggleButton(
                soundEnabled = restSoundEnabled,
                contentDescription = if (restSoundEnabled) {
                    strings.muteRestBeepDesc
                } else {
                    strings.unmuteRestBeepDesc
                },
                onClick = onToggleRestSound,
            )
        }
    }
}

@Composable
internal fun RestSoundToggleButton(
    soundEnabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 17.dp,
) {
    val p = LocalWearPalette.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (soundEnabled) p.surfaceElevated else p.surface)
            .border(
                1.dp,
                if (soundEnabled) p.border else p.border.copy(alpha = 0.65f),
                CircleShape,
            )
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (soundEnabled) {
                Icons.AutoMirrored.Rounded.VolumeUp
            } else {
                Icons.AutoMirrored.Rounded.VolumeOff
            },
            contentDescription = null,
            tint = if (soundEnabled) p.inkPrimary else p.inkSecondary,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun DisconnectedPill(
    label: String,
    modifier: Modifier = Modifier,
) {
    val p = LocalWearPalette.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(p.surfaceElevated.copy(alpha = 0.92f))
            .border(1.dp, p.border, CircleShape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = label,
            tint = p.inkSecondary,
            modifier = Modifier.size(10.dp),
        )
        Text(
            text = label,
            color = p.inkSecondary,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
internal fun CircleNavButton(
    enabled: Boolean,
    isNext: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val p = LocalWearPalette.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (enabled) p.surfaceElevated else p.surface)
            .border(1.dp, if (enabled) p.border else p.surface, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isNext) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
            contentDescription = contentDescription,
            tint = if (enabled) p.inkPrimary else p.border,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun AdjustStepperCard(
    header: String,
    value: String,
    selected: Boolean,
    decreaseDescription: String,
    increaseDescription: String,
    onSelect: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    val p = LocalWearPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(p.surface)
            .border(1.dp, if (selected) p.accent else p.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(p.surfaceElevated)
                .semantics { contentDescription = decreaseDescription }
                .clickable(role = Role.Button, onClick = onDecrement),
            contentAlignment = Alignment.Center,
        ) {
            Text("−", color = p.inkPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = header,
                color = p.inkSecondary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = value,
                color = p.inkPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(p.surfaceElevated)
                .semantics { contentDescription = increaseDescription }
                .clickable(role = Role.Button, onClick = onIncrement),
            contentAlignment = Alignment.Center,
        ) {
            Text("+", color = p.inkPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
