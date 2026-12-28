package `in`.satishyadav.setulan.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.satishyadav.setulan.data.model.NearbyDevice
import `in`.satishyadav.setulan.data.model.SessionUiState
import `in`.satishyadav.setulan.ui.theme.SetuLanThemeExtras

@Composable
fun SessionControlCard(
    state: SessionUiState,
    onToggleSharing: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onCopyPin: (String) -> Unit,
    onRefreshPin: () -> Unit,
    onNearbyDeviceClick: (NearbyDevice) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = SetuLanThemeExtras.colors
    val dotColor by animateColorAsState(
        targetValue = if (state.isSharing) extras.success else extras.mutedText.copy(alpha = 0.6f),
        label = "sessionStatusDot"
    )
    val pillBg by animateColorAsState(
        targetValue = if (state.isSharing) extras.successContainer else MaterialTheme.colorScheme.surfaceVariant,
        label = "sessionStatusBg"
    )

    val qrPayload = state.serverUrl?.let { url ->
        if (state.sessionPin.isNotBlank()) "$url?pin=${state.sessionPin}" else url
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Row 1: Live status pill + Start/Stop Sharing toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = pillBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = if (state.isSharing) {
                                "LAN Active • Auto-off ${state.formattedAutoOff}"
                            } else {
                                "Ready • Auto-off ${state.formattedAutoOff}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (state.isSharing) extras.success else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onToggleSharing,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                    colors = if (state.isSharing) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = extras.dangerContainer,
                            contentColor = extras.danger
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                ) {
                    Icon(
                        imageVector = if (state.isSharing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (state.isSharing) "Stop" else "Start Sharing",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Row 2: Local IP URL + 4-digit PIN (Left) | Crisp QR Code (Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Local IP URL Box
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = extras.cardContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LOCAL URL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                                Text(
                                    text = state.serverUrl ?: "http://—:—:${state.serverPort}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { state.serverUrl?.let(onCopyUrl) },
                                enabled = state.serverUrl != null,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy local URL",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Bold 4-digit Session PIN Box
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = extras.cardContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pin,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SESSION PIN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                                Text(
                                    text = if (state.sessionPin.isNotBlank()) {
                                        state.sessionPin.toCharArray().joinToString(" ")
                                    } else {
                                        "— — — —"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 2.sp
                                    ),
                                    color = if (state.sessionPin.isNotBlank()) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        extras.mutedText
                                    }
                                )
                            }
                            IconButton(
                                onClick = { if (state.sessionPin.isNotBlank()) onCopyPin(state.sessionPin) },
                                enabled = state.sessionPin.isNotBlank(),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy PIN",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            IconButton(
                                onClick = onRefreshPin,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh PIN",
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                // Crisp ZXing QR Code
                QrCodeImage(
                    content = qrPayload,
                    size = 96.dp
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Row 3: Nearby Android devices strip (NsdManager mDNS)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = null,
                        tint = if (state.isSharing) MaterialTheme.colorScheme.primary else extras.mutedText,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Nearby",
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.mutedText
                    )
                }

                if (state.nearbyDevices.isEmpty()) {
                    Text(
                        text = if (state.isSharing) {
                            "Scanning via mDNS…"
                        } else {
                            "Start sharing to discover Android peers"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(state.nearbyDevices, key = { it.id }) { device ->
                            Surface(
                                onClick = { onNearbyDeviceClick(device) },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Devices,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
