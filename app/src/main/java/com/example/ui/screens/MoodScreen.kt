package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AvatarChoice
import com.example.data.MemberState
import com.example.data.MoodEntry
import com.example.data.MoodOption
import com.example.data.ReactionOption
import com.example.ui.components.InteractiveReactionChip
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.formatRelativeTime
import com.example.ui.components.moodIcon
import com.example.ui.theme.moodAccentColor
import kotlin.math.roundToInt

@Composable
fun MoodScreen(
    currentUserId: String,
    myMember: MemberState?,
    partnerMember: MemberState?,
    moodHistory: List<MoodEntry>,
    onShareMood: (MoodOption, Int, String) -> Unit,
    onSendReaction: (ReactionOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedMood by remember(myMember?.moodKey) {
        mutableStateOf(MoodOption.fromKey(myMember?.moodKey))
    }
    var intensity by remember(myMember?.moodIntensity) {
        mutableFloatStateOf((myMember?.moodIntensity ?: 4L).toFloat().coerceIn(1f, 5f))
    }
    var note by remember(myMember?.moodNote) {
        mutableStateOf(myMember?.moodNote.orEmpty())
    }

    val selectedAccent = moodAccentColor(selectedMood.key)
    val myAvatar = AvatarChoice.fromKey(myMember?.avatarChoice)
    val partnerAvatar = AvatarChoice.fromKey(
        partnerMember?.avatarChoice ?: if (myAvatar == AvatarChoice.PARTNER_A) AvatarChoice.PARTNER_B.key else AvatarChoice.PARTNER_A.key,
    )
    val myName = myMember?.displayName?.ifBlank { stringResource(R.string.room_me_default) }
        ?: stringResource(R.string.room_me_default)
    val partnerName = partnerMember?.displayName?.ifBlank { stringResource(R.string.room_partner_default) }
        ?: stringResource(R.string.room_partner_default)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Dual live partner mood showcase
        item {
            DualMoodShowcaseCard(
                myName = myName,
                myAvatar = myAvatar,
                myMember = myMember,
                partnerName = partnerName,
                partnerAvatar = partnerAvatar,
                partnerMember = partnerMember,
            )
        }

        // Instant feeling bursts
        item {
            Column {
                Text(
                    text = stringResource(R.string.mood_quick_bursts),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReactionOption.entries.forEach { reaction ->
                        InteractiveReactionChip(
                            reaction = reaction,
                            onClick = { onSendReaction(reaction) },
                        )
                    }
                }
            }
        }

        // Interactive Mood Selector
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, selectedAccent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.mood_pick_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.mood_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))

                    val rows = MoodOption.entries.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowItems.forEach { mood ->
                                    MoodTile3D(
                                        mood = mood,
                                        selected = mood == selectedMood,
                                        onClick = { selectedMood = mood },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.mood_intensity_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        IntensityDots(
                            level = intensity.roundToInt(),
                            accent = selectedAccent,
                        )
                    }
                    Slider(
                        value = intensity,
                        onValueChange = { intensity = it },
                        valueRange = 1f..5f,
                        steps = 3,
                        colors = SliderDefaults.colors(
                            thumbColor = selectedAccent,
                            activeTrackColor = selectedAccent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mood_intensity_slider"),
                    )

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { if (it.length <= 140) note = it },
                        label = { Text(stringResource(R.string.mood_note_label)) },
                        placeholder = { Text(stringResource(R.string.mood_note_placeholder)) },
                        maxLines = 2,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mood_note_input"),
                    )

                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { onShareMood(selectedMood, intensity.roundToInt(), note) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = selectedAccent,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("share_mood_button"),
                    ) {
                        Icon(moodIcon(selectedMood.key), contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${stringResource(R.string.mood_share_button)} · ${selectedMood.label}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }

        // Shared mood history timeline
        item {
            Text(
                text = stringResource(R.string.mood_history_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (moodHistory.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.mood_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        } else {
            items(moodHistory.take(20), key = { it.id.ifBlank { "${it.senderId}_${it.moodKey}_${it.createdAt}" } }) { entry ->
                val isMine = entry.senderId == currentUserId
                val mood = MoodOption.fromKey(entry.moodKey)
                val accent = moodAccentColor(mood.key)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PartnerAvatar(
                            avatarChoice = if (isMine) myAvatar else partnerAvatar,
                            size = 40.dp,
                            borderColor = accent,
                            contentDescription = if (isMine) myName else partnerName,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isMine) myName else partnerName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = accent.copy(alpha = 0.18f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(moodIcon(mood.key), contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(mood.label, style = MaterialTheme.typography.labelSmall, color = accent)
                                    }
                                }
                            }
                            if (entry.note.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = entry.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                IntensityDots(level = entry.intensity.toInt().coerceIn(1, 5), accent = accent)
                                Text(
                                    text = formatRelativeTime(entry.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun DualMoodShowcaseCard(
    myName: String,
    myAvatar: AvatarChoice,
    myMember: MemberState?,
    partnerName: String,
    partnerAvatar: AvatarChoice,
    partnerMember: MemberState?,
) {
    val myMood = MoodOption.fromKey(myMember?.moodKey)
    val partnerMood = MoodOption.fromKey(partnerMember?.moodKey)
    val myColor = moodAccentColor(myMood.key)
    val partnerColor = moodAccentColor(partnerMood.key)

    val beat by rememberInfiniteTransition(label = "heart_beat").animateFloat(
        initialValue = 0.92f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "beat_scale",
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        border = BorderStroke(
            1.2.dp,
            Brush.horizontalGradient(listOf(myColor.copy(alpha = 0.6f), partnerColor.copy(alpha = 0.6f))),
        ),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(
                Brush.linearGradient(
                    listOf(
                        myColor.copy(alpha = 0.2f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        partnerColor.copy(alpha = 0.2f),
                    ),
                ),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PartnerMoodColumn(
                name = myName,
                avatar = myAvatar,
                mood = myMood,
                intensity = (myMember?.moodIntensity ?: 4L).toInt(),
                note = myMember?.moodNote.orEmpty(),
                timeLabel = formatRelativeTime(myMember?.moodUpdatedAt ?: myMember?.updatedAt),
                accent = myColor,
                modifier = Modifier.weight(1f),
            )

            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(40.dp)
                    .graphicsLayer {
                        scaleX = beat
                        scaleY = beat
                    },
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            PartnerMoodColumn(
                name = partnerName,
                avatar = partnerAvatar,
                mood = partnerMood,
                intensity = (partnerMember?.moodIntensity ?: 4L).toInt(),
                note = partnerMember?.moodNote?.ifBlank { if (partnerMember == null) "Henüz bağlanmadı" else "" }
                    ?: "Henüz bağlanmadı",
                timeLabel = if (partnerMember != null) {
                    formatRelativeTime(partnerMember.moodUpdatedAt ?: partnerMember.updatedAt)
                } else {
                    "—"
                },
                accent = partnerColor,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PartnerMoodColumn(
    name: String,
    avatar: AvatarChoice,
    mood: MoodOption,
    intensity: Int,
    note: String,
    timeLabel: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PartnerAvatar(
            avatarChoice = avatar,
            size = 62.dp,
            borderColor = accent,
            borderWidth = 2.5.dp,
            contentDescription = name,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = accent.copy(alpha = 0.2f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(moodIcon(mood.key), contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = mood.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = accent,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        IntensityDots(level = intensity.coerceIn(1, 5), accent = accent)
        if (note.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "“$note”",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        )
    }
}

@Composable
private fun MoodTile3D(
    mood: MoodOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = moodAccentColor(mood.key)
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.03f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.65f),
        label = "mood_tile_scale",
    )
    val tilt by animateFloatAsState(
        targetValue = if (selected) -4f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.65f),
        label = "mood_tile_tilt",
    )

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
        ),
        shadowElevation = if (selected) 8.dp else 0.dp,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationX = tilt
                cameraDistance = 12f * density
            }
            .testTag("mood_tile_${mood.key}")
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = if (selected) 0.34f else 0.16f),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = moodIcon(mood.key),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mood.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = mood.shortHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun IntensityDots(level: Int, accent: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 1..5) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (i <= level) accent else accent.copy(alpha = 0.2f)),
            )
        }
    }
}
