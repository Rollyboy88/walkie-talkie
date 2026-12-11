package com.rollyboy.walkietalkie.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rollyboy.walkietalkie.R
import com.rollyboy.walkietalkie.data.UserProfile
import com.rollyboy.walkietalkie.ui.theme.WalkieColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembersSheet(
    state: WalkieUiState,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val otherChannelPeers = state.allPeers.filter { it.channel != state.profile.channel }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = WalkieColors.GraphiteCard,
        contentColor = WalkieColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_members),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text(
                        text = "Channel ${"%02d".format(state.profile.channel)} • ${state.onlineCount} Online",
                        color = WalkieColors.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "All connected people & IDs on this signal",
                        color = WalkieColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    MemberRowCard(
                        name = "${state.profile.displayName} (You)",
                        userId = state.profile.userId,
                        ipText = state.localIpSummary.ifBlank { "This device" },
                        statusText = if (state.isTalking) "Speaking now" else "You",
                        accentColor = if (state.isTalking) WalkieColors.Connected else WalkieColors.Orange
                    )
                }

                items(state.channelPeers, key = { it.id }) { peer ->
                    MemberRowCard(
                        name = peer.name,
                        userId = peer.id,
                        ipText = peer.ip,
                        statusText = if (peer.isTalking) "Speaking now" else "Online",
                        accentColor = if (peer.isTalking) WalkieColors.Connected else WalkieColors.CyanAccent
                    )
                }

                if (otherChannelPeers.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "On Other Channels (${otherChannelPeers.size})",
                            color = WalkieColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    items(otherChannelPeers, key = { "other_${it.id}" }) { peer ->
                        MemberRowCard(
                            name = peer.name,
                            userId = peer.id,
                            ipText = "Channel ${"%02d".format(peer.channel)}",
                            statusText = "Ch ${"%02d".format(peer.channel)}",
                            accentColor = WalkieColors.Highlight
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberRowCard(
    name: String,
    userId: String,
    ipText: String,
    statusText: String,
    accentColor: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = WalkieColors.GraphiteChip,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.22f))
                    .border(1.5.dp, accentColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_avatar),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    color = WalkieColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "ID: $userId  •  $ipText",
                    color = WalkieColors.TextSecondary,
                    fontSize = 12.sp
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accentColor.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = statusText,
                    color = accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsSheet(
    state: WalkieUiState,
    onSelectChannel: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val channels = (1..16).toList()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = WalkieColors.GraphiteCard,
        contentColor = WalkieColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Select Channel (Signal)",
                color = WalkieColors.TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(380.dp)
            ) {
                items(channels) { ch ->
                    val isSelected = ch == state.profile.channel
                    val peerCount = state.allPeers.count { it.channel == ch } + if (isSelected) 1 else 0
                    val peerNames = buildList {
                        if (isSelected) add("You")
                        state.allPeers.filter { it.channel == ch }.forEach { add(it.name) }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectChannel(ch) },
                        color = if (isSelected) WalkieColors.Orange.copy(alpha = 0.16f) else WalkieColors.GraphiteChip,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.2.dp,
                            if (isSelected) WalkieColors.Orange else WalkieColors.Divider
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Channel ${"%02d".format(ch)}",
                                    color = WalkieColors.TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (peerNames.isNotEmpty()) {
                                    Text(
                                        text = peerNames.joinToString(", "),
                                        color = WalkieColors.CyanAccent,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            Text(
                                text = "$peerCount online",
                                color = if (peerCount > 0) WalkieColors.Connected else WalkieColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileSettingsScreen(
    profile: UserProfile,
    localIpSummary: String,
    onGenerateId: () -> String,
    onSave: (name: String, id: String, rogerBeep: Boolean) -> Unit,
    onBack: () -> Unit
) {
    var name by remember(profile) { mutableStateOf(profile.displayName) }
    var userId by remember(profile) { mutableStateOf(profile.userId) }
    var rogerBeep by remember(profile) { mutableStateOf(profile.rogerBeep) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WalkieColors.Graphite)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Profile & Settings",
                    color = WalkieColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onBack) {
                    Text("Back", color = WalkieColors.Orange, fontSize = 16.sp)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = WalkieColors.GraphiteCard,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, WalkieColors.Divider)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Your Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = WalkieColors.Orange,
                            unfocusedBorderColor = WalkieColors.Divider,
                            focusedLabelColor = WalkieColors.Highlight,
                            unfocusedLabelColor = WalkieColors.TextSecondary,
                            focusedTextColor = WalkieColors.TextPrimary,
                            unfocusedTextColor = WalkieColors.TextPrimary,
                            focusedContainerColor = WalkieColors.Graphite,
                            unfocusedContainerColor = WalkieColors.Graphite
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(WalkieColors.Graphite)
                            .border(1.dp, WalkieColors.Divider, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Radio ID", color = WalkieColors.TextSecondary, fontSize = 11.sp)
                            Text(userId, color = WalkieColors.Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { userId = onGenerateId() }) {
                            Text("New ID", color = WalkieColors.Highlight)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Walkie Roger Beep", color = WalkieColors.TextPrimary, fontSize = 15.sp)
                            Text("Play tone on talk start/release", color = WalkieColors.TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = rogerBeep,
                            onCheckedChange = { rogerBeep = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = WalkieColors.Orange
                            )
                        )
                    }

                    Text(
                        text = "Active Wi-Fi / Hotspot IP: ${localIpSummary.ifBlank { "Not connected" }}",
                        color = WalkieColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Button(
                onClick = {
                    if (name.trim().isNotEmpty()) {
                        onSave(name.trim(), userId, rogerBeep)
                        onBack()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WalkieColors.Orange,
                    contentColor = Color.White
                )
            ) {
                Text("Save Profile", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiDirectSheet(
    state: WalkieUiState,
    hasP2pPermission: Boolean,
    onRequestPermission: () -> Unit,
    onScan: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = WalkieColors.GraphiteCard,
        contentColor = WalkieColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Wi-Fi Direct (No Internet/Hotspot)",
                        color = WalkieColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.wifiDirect.statusText,
                        color = if (state.wifiDirect.isConnected) WalkieColors.Connected else WalkieColors.CyanAccent,
                        fontSize = 12.sp
                    )
                }
                if (state.wifiDirect.isConnected) {
                    TextButton(onClick = onDisconnect) {
                        Text("Disconnect", color = WalkieColors.Highlight, fontSize = 13.sp)
                    }
                }
            }

            if (!hasP2pPermission) {
                Surface(
                    color = WalkieColors.GraphiteChip,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, WalkieColors.Highlight)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Allow Nearby Wi-Fi Devices / Location permission so this phone can discover nearby Walkie Talkie phones.",
                            color = WalkieColors.TextPrimary,
                            fontSize = 13.sp
                        )
                        Button(
                            onClick = onRequestPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = WalkieColors.Orange)
                        ) {
                            Text("Grant Permission")
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onScan,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, WalkieColors.CyanAccent.copy(alpha = 0.7f))
                ) {
                    Text("Scan Nearby Phones", color = WalkieColors.CyanAccent, fontWeight = FontWeight.SemiBold)
                }

                if (state.wifiDirect.peers.isEmpty()) {
                    Text(
                        text = "No nearby devices found yet. Ensure Wi-Fi is ON on both phones and open Walkie Talkie on the other phone.",
                        color = WalkieColors.TextSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(260.dp)
                    ) {
                        items(state.wifiDirect.peers, key = { it.deviceAddress }) { peer ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onConnectPeer(peer.deviceAddress) },
                                color = WalkieColors.GraphiteChip,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (peer.isWalkieApp) WalkieColors.Orange else WalkieColors.Divider
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (peer.isWalkieApp) "${peer.walkieName} (${peer.deviceName})" else peer.deviceName,
                                            color = WalkieColors.TextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (peer.isWalkieApp) "Walkie ID: ${peer.walkieId}" else peer.deviceAddress,
                                            color = if (peer.isWalkieApp) WalkieColors.CyanAccent else WalkieColors.TextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Text(
                                        text = when (peer.status) {
                                            0 -> "Connected"
                                            1 -> "Invited"
                                            else -> "Tap to Connect"
                                        },
                                        color = if (peer.status == 0) WalkieColors.Connected else WalkieColors.Highlight,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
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
