package com.forge.workout.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.forge.workout.wear.protocol.WearWorkoutSnapshot
import kotlinx.coroutines.launch

@Composable
internal fun OutlineWatchPage(
    snapshot: WearWorkoutSnapshot,
    strings: WearUiStrings,
    isPageActive: Boolean,
    restSoundEnabled: Boolean,
    onToggleRestSound: () -> Unit,
    onSelectEntry: (Int) -> Unit,
) {
    val p = LocalWearPalette.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isPageActive) {
        if (isPageActive) {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
                // Ignore if focus host detaches during transition.
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .onRotaryScrollEvent { event ->
                scope.launch {
                    listState.scrollBy(event.verticalScrollPixels)
                }
                true
            }
            .focusRequester(focusRequester)
            .focusable(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 36.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Text(
                text = snapshot.routineName.ifBlank { strings.outlineTitle },
                color = p.inkSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            )
        }
        itemsIndexed(snapshot.entriesOutline, key = { _, item -> item.entryId }) { idx, item ->
            val isFocused = idx == snapshot.focusedEntryIndex
            val isDone = item.totalSets > 0 && item.completedSets >= item.totalSets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isFocused) p.accentTint else p.surface)
                    .border(
                        1.dp,
                        if (isFocused) p.accent else p.border,
                        RoundedCornerShape(14.dp),
                    )
                    .clickable(role = Role.Button) { onSelectEntry(idx) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = item.exerciseName,
                    color = if (isFocused) p.onAccentTint else p.inkPrimary,
                    fontSize = 12.sp,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isDone) "✓ ${item.completedSets}/${item.totalSets}" else "${item.completedSets}/${item.totalSets}",
                    color = if (isDone) p.success else p.inkSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        item(key = "rest_beep_toggle") {
            val toggleDesc = if (restSoundEnabled) {
                strings.muteRestBeepDesc
            } else {
                strings.unmuteRestBeepDesc
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (restSoundEnabled) p.surfaceElevated else p.surface)
                    .border(
                        1.dp,
                        if (restSoundEnabled) p.border else p.border.copy(alpha = 0.65f),
                        RoundedCornerShape(14.dp),
                    )
                    .semantics { contentDescription = toggleDesc }
                    .clickable(role = Role.Button, onClick = onToggleRestSound)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (restSoundEnabled) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = null,
                    tint = if (restSoundEnabled) p.inkPrimary else p.inkSecondary,
                    modifier = Modifier.size(17.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.restBeepLabel,
                        color = if (restSoundEnabled) p.inkPrimary else p.inkSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (restSoundEnabled) strings.restBeepOn else strings.restBeepMuted,
                        color = if (restSoundEnabled) p.onAccentTint else p.inkSecondary.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
