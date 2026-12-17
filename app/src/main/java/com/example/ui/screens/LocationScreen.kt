package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.AvatarChoice
import com.example.data.MemberState
import com.example.media.LocationFix
import com.example.media.formatDistanceTurkish
import com.example.media.haversineMeters
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalFistigimColors
import com.example.ui.theme.MapPinBlue
import com.example.ui.theme.MapPinRed

@Composable
fun LocationScreen(
    myMember: MemberState?,
    partnerMember: MemberState?,
    sharingLocally: Boolean,
    lastLocalFix: LocationFix?,
    onStartSharing: () -> Unit,
    onStopSharing: () -> Unit,
    modifier: Modifier = Modifier,
    isGuest: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val ext = LocalFistigimColors.current

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    var permissionGranted by remember { mutableStateOf(hasLocationPermission()) }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var panelExpanded by rememberSaveable { mutableStateOf(true) }
    var bottomCardHeightPx by remember { mutableIntStateOf(0) }
    val bottomCardHeightDp = with(density) { bottomCardHeightPx.toDp() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        permissionGranted = granted
        if (granted) {
            permissionDeniedOnce = false
            onStartSharing()
        } else {
            permissionDeniedOnce = true
            onStopSharing()
        }
    }

    val myAvatar = AvatarChoice.fromKey(myMember?.avatarChoice)
    val partnerAvatar = AvatarChoice.fromKey(
        partnerMember?.avatarChoice ?: if (myAvatar == AvatarChoice.PARTNER_A) AvatarChoice.PARTNER_B.key else AvatarChoice.PARTNER_A.key,
    )
    val youLabel = stringResource(R.string.location_you)
    val partnerName = partnerMember?.displayName?.ifBlank { stringResource(R.string.room_partner_default) }
        ?: stringResource(R.string.room_partner_default)

    val myPin = remember(sharingLocally, lastLocalFix, myMember, myAvatar, youLabel) {
        val lat = lastLocalFix?.latitude ?: myMember?.latitude ?: 0.0
        val lon = lastLocalFix?.longitude ?: myMember?.longitude ?: 0.0
        val acc = lastLocalFix?.accuracyMeters ?: myMember?.accuracyMeters ?: 0.0
        val hasFix = (lat != 0.0 || lon != 0.0) && (sharingLocally || myMember?.sharingLocation == true)
        if (hasFix) {
            MapPinData("me", youLabel, lat, lon, acc, myAvatar, MapPinBlue, true)
        } else {
            null
        }
    }

    val partnerPin = remember(partnerMember, partnerAvatar, partnerName) {
        val p = partnerMember
        val hasFix = p != null && p.sharingLocation && (p.latitude != 0.0 || p.longitude != 0.0)
        if (hasFix && p != null) {
            MapPinData("partner", partnerName, p.latitude, p.longitude, p.accuracyMeters, partnerAvatar, MapPinRed, false)
        } else {
            null
        }
    }

    val pins = remember(myPin, partnerPin) { listOfNotNull(myPin, partnerPin) }
    val distanceLabel = remember(myPin, partnerPin) {
        if (myPin != null && partnerPin != null) {
            val meters = haversineMeters(myPin.latitude, myPin.longitude, partnerPin.latitude, partnerPin.longitude)
            formatDistanceTurkish(meters)
        } else {
            null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Full-bleed HD Google Maps-style live map
        OsmTileMap(
            pins = pins,
            distanceLabel = distanceLabel,
            controlsBottomPadding = bottomCardHeightDp,
            controlsTopPadding = 64.dp,
            modifier = Modifier.fillMaxSize(),
        )

        // Floating top status / live distance pill
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            border = BorderStroke(
                1.dp,
                when {
                    distanceLabel != null -> MapPinBlue.copy(alpha = 0.65f)
                    sharingLocally -> ext.online.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                },
            ),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                .widthIn(max = 520.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = when {
                        distanceLabel != null -> Icons.Rounded.Favorite
                        sharingLocally -> Icons.Rounded.LocationOn
                        else -> Icons.Rounded.LocationOff
                    },
                    contentDescription = null,
                    tint = when {
                        distanceLabel != null -> MapPinRed
                        sharingLocally -> ext.online
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                val statusText = when {
                    isGuest && sharingLocally && myPin == null -> stringResource(R.string.location_waiting_gps)
                    isGuest && sharingLocally -> stringResource(R.string.guest_location_active_badge)
                    isGuest -> stringResource(R.string.guest_location_idle_badge)
                    distanceLabel != null -> stringResource(R.string.location_distance_format, distanceLabel)
                    sharingLocally && myPin == null -> stringResource(R.string.location_waiting_gps)
                    sharingLocally && partnerPin == null -> stringResource(R.string.location_partner_hidden)
                    partnerPin != null -> stringResource(R.string.location_partner_sharing_format, partnerName)
                    else -> stringResource(R.string.location_sharing_disabled_badge)
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Collapsible floating bottom sheet card (measured dynamically for map controls)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .onSizeChanged { bottomCardHeightPx = it.height }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(top = 8.dp, bottom = 14.dp, start = 16.dp, end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Subtle sheet drag-handle indicator
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(if (isGuest) R.string.guest_location_toggle else R.string.location_share_toggle),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(if (isGuest) R.string.guest_location_subtitle else R.string.location_share_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = sharingLocally,
                            onCheckedChange = { wantShare ->
                                if (wantShare) {
                                    if (hasLocationPermission()) {
                                        permissionGranted = true
                                        onStartSharing()
                                    } else {
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                            ),
                                        )
                                    }
                                } else {
                                    onStopSharing()
                                }
                            },
                            modifier = Modifier.testTag("location_share_switch"),
                        )
                        IconButton(
                            onClick = { panelExpanded = !panelExpanded },
                            modifier = Modifier.testTag("location_panel_toggle"),
                        ) {
                            Icon(
                                imageVector = if (panelExpanded) {
                                    Icons.Rounded.KeyboardArrowDown
                                } else {
                                    Icons.Rounded.KeyboardArrowUp
                                },
                                contentDescription = stringResource(
                                    if (panelExpanded) R.string.location_panel_collapse else R.string.location_panel_expand,
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    if (permissionDeniedOnce && !permissionGranted) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.location_permission_needed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                        ),
                                    )
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("location_grant_permission_button"),
                            ) {
                                Text(stringResource(R.string.location_permission_grant))
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = panelExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LocationStatusPill(
                                name = youLabel,
                                avatar = myAvatar,
                                active = sharingLocally,
                                detail = if (sharingLocally && myPin != null) {
                                    stringResource(
                                        R.string.location_accuracy_format,
                                        myPin.accuracyMeters.toInt(),
                                        formatRelativeTime(myMember?.locationUpdatedAt),
                                    )
                                } else if (sharingLocally) {
                                    stringResource(R.string.location_waiting_gps)
                                } else {
                                    stringResource(R.string.location_sharing_off)
                                },
                                accent = if (sharingLocally) MapPinBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            LocationStatusPill(
                                name = partnerName,
                                avatar = partnerAvatar,
                                active = partnerPin != null,
                                detail = if (isGuest) {
                                    stringResource(R.string.guest_location_partner_hint)
                                } else if (partnerPin != null) {
                                    stringResource(
                                        R.string.location_accuracy_format,
                                        partnerPin.accuracyMeters.toInt(),
                                        formatRelativeTime(partnerMember?.locationUpdatedAt),
                                    )
                                } else if (partnerMember == null) {
                                    stringResource(R.string.location_partner_waiting)
                                } else {
                                    stringResource(R.string.location_sharing_off)
                                },
                                accent = if (partnerPin != null) MapPinRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocationStatusPill(
    name: String,
    avatar: AvatarChoice,
    active: Boolean,
    detail: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (active) accent.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PartnerAvatar(
                avatarChoice = avatar,
                size = 34.dp,
                borderColor = accent,
                borderWidth = if (active) 2.dp else 1.5.dp,
                online = active,
                contentDescription = name,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
