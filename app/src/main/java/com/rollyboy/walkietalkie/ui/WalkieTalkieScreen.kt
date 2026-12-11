package com.rollyboy.walkietalkie.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rollyboy.walkietalkie.R
import com.rollyboy.walkietalkie.ui.theme.WalkieColors

@Composable
fun WalkieTalkieScreen(
    state: WalkieUiState,
    onSettingsClick: () -> Unit,
    onChannelCardClick: () -> Unit,
    onMembersClick: () -> Unit,
    onTalkPressStart: () -> Unit,
    onTalkPressRelease: () -> Unit,
    onChannelsClick: () -> Unit,
    onSpeakerClick: () -> Unit,
    onDismissStatusMessage: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pttPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val hasLan = state.localIpSummary.isNotBlank()
    val statusDotColor = when {
        state.isTalking -> WalkieColors.Orange
        state.activeSpeakerName != null -> WalkieColors.Connected
        hasLan -> WalkieColors.Connected
        else -> WalkieColors.Highlight
    }
    val channelStatusText = when {
        state.isTalking -> "Transmitting..."
        state.activeSpeakerName != null -> "Speaking: ${state.activeSpeakerName}"
        hasLan -> "Connected"
        else -> "Connect Wi-Fi / Hotspot"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WalkieColors.Graphite)
    ) {
        Image(
            painter = painterResource(id = R.drawable.bg_graphite),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Top Header matching Walkie-Talkie-Fullscreen.png
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(24.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(WalkieColors.Orange)
                    )
                    Text(
                        text = "Walkie Talkie",
                        color = WalkieColors.TextPrimary,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_settings),
                        contentDescription = "Profile & Settings",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Channel Selector Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(18.dp),
                        ambientColor = WalkieColors.Orange.copy(alpha = 0.45f),
                        spotColor = WalkieColors.Orange.copy(alpha = 0.45f)
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onChannelCardClick),
                color = WalkieColors.GraphiteCard.copy(alpha = 0.94f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, WalkieColors.Orange)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_radio),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(38.dp)
                            .background(WalkieColors.Divider)
                    )
                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Channel ${"%02d".format(state.profile.channel)}",
                            color = WalkieColors.TextPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor)
                            )
                            Text(
                                text = channelStatusText,
                                color = WalkieColors.TextPrimary.copy(alpha = 0.9f),
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Icon(
                        painter = painterResource(id = R.drawable.ic_chevron),
                        contentDescription = "Switch Channel",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Online Count & Live Member Chips (clickable to inspect full Names & IDs!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onMembersClick)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_members),
                        contentDescription = "Online Members",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "${state.onlineCount} online",
                        color = WalkieColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(WalkieColors.Divider)
                )

                // Your own chip
                MemberChip(
                    label = "You (${state.profile.displayName})",
                    isSelf = true,
                    isSpeaking = state.isTalking,
                    onClick = onMembersClick
                )

                // Other peers on this channel
                state.channelPeers.forEach { peer ->
                    MemberChip(
                        label = peer.name,
                        isSelf = false,
                        isSpeaking = peer.isTalking,
                        onClick = onMembersClick
                    )
                }
            }

            // Optional Warning / Permission Banner
            AnimatedVisibility(visible = state.statusMessage != null) {
                state.statusMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = WalkieColors.GraphiteCard,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, WalkieColors.Highlight.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                color = WalkieColors.TextPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissStatusMessage) {
                                Text("OK", color = WalkieColors.Highlight, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Big Circular Orange Push-To-Talk Button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(276.dp)
                    .scale(if (state.isTalking || state.activeSpeakerName != null) pulseScale else 1.0f)
            ) {
                // Soft outer aura ring
                Box(
                    modifier = Modifier
                        .size(274.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    WalkieColors.Orange.copy(alpha = if (state.isTalking) 0.55f else 0.25f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Main PTT Sphere
                Box(
                    modifier = Modifier
                        .size(246.dp)
                        .shadow(
                            elevation = if (state.isTalking) 30.dp else 18.dp,
                            shape = CircleShape,
                            ambientColor = WalkieColors.Orange,
                            spotColor = WalkieColors.Orange
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = if (state.isTalking) {
                                    listOf(Color(0xFFFFB238), Color(0xFFFF6D00), Color(0xFFE04000))
                                } else {
                                    listOf(Color(0xFFFF9B21), WalkieColors.Orange, WalkieColors.OrangeDeep)
                                }
                            )
                        )
                        .border(
                            width = if (state.isTalking) 4.dp else 2.5.dp,
                            color = if (state.isTalking) Color.White.copy(alpha = 0.85f) else WalkieColors.Highlight,
                            shape = CircleShape
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    onTalkPressStart()
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        onTalkPressRelease()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_microphone),
                            contentDescription = "Hold to Talk",
                            tint = Color.White,
                            modifier = Modifier.size(92.dp)
                        )
                        Text(
                            text = if (state.isTalking) "Talking..." else "Hold to Talk",
                            color = Color.White,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = when {
                    state.isTalking -> "Release to listen"
                    state.activeSpeakerName != null -> "Receiving from ${state.activeSpeakerName}..."
                    else -> "Release to listen"
                },
                color = if (state.isTalking) WalkieColors.Highlight else WalkieColors.TextSecondary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.weight(1f))

            // Bottom Controls (Channels | Speaker)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BottomControlButton(
                    label = "Channels",
                    iconRes = R.drawable.ic_channels,
                    isActive = false,
                    onClick = onChannelsClick
                )

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(48.dp)
                        .background(WalkieColors.Divider)
                )

                BottomControlButton(
                    label = if (state.profile.speakerOn) "Speaker" else "Earpiece",
                    iconRes = R.drawable.ic_speaker,
                    isActive = state.profile.speakerOn,
                    onClick = onSpeakerClick
                )
            }
        }
    }
}

@Composable
private fun MemberChip(
    label: String,
    isSelf: Boolean,
    isSpeaking: Boolean,
    onClick: () -> Unit
) {
    val accent = when {
        isSpeaking -> WalkieColors.Connected
        isSelf -> WalkieColors.Orange
        else -> WalkieColors.CyanAccent
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(WalkieColors.GraphiteChip)
            .border(
                width = if (isSpeaking) 1.5.dp else 1.dp,
                color = accent.copy(alpha = if (isSpeaking) 0.95f else 0.45f),
                shape = RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(start = 5.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.25f))
                .border(1.dp, accent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_avatar),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = label,
            color = WalkieColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun BottomControlButton(
    label: String,
    iconRes: Int,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(
                    if (isActive) WalkieColors.Orange.copy(alpha = 0.22f)
                    else WalkieColors.GraphiteCard
                )
                .border(
                    width = 1.8.dp,
                    color = if (isActive) WalkieColors.Highlight else WalkieColors.Orange,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
        Text(
            text = label,
            color = WalkieColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
