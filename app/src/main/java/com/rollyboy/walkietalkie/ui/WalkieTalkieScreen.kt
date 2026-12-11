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
import androidx.compose.ui.draw.alpha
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
    onDirectClick: () -> Unit,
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
            animation = tween(480),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val greenGlowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(420),
            repeatMode = RepeatMode.Reverse
        ),
        label = "greenGlowAlpha"
    )

    val isReceiving = !state.isTalking && state.activeSpeakerName != null
    val hasLan = state.localIpSummary.isNotBlank() || state.wifiDirect.isConnected
    val statusDotColor = when {
        state.isTalking -> WalkieColors.Orange
        isReceiving -> WalkieColors.Connected
        hasLan -> WalkieColors.Connected
        state.wifiDirect.isEnabled -> WalkieColors.CyanAccent
        else -> WalkieColors.Highlight
    }
    val channelStatusText = when {
        state.isTalking -> "Transmitting..."
        isReceiving -> "Incoming: ${state.activeSpeakerName}"
        state.wifiDirect.isConnected -> "Wi-Fi Direct Connected"
        hasLan -> "Connected"
        else -> "Turn ON Wi-Fi for Direct"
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

            // Top Header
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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Clickable Wi-Fi Direct pill
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onDirectClick),
                        color = if (state.wifiDirect.isConnected) {
                            WalkieColors.Connected.copy(alpha = 0.16f)
                        } else {
                            WalkieColors.GraphiteCard
                        },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(
                            1.dp,
                            if (state.wifiDirect.isConnected) WalkieColors.Connected else WalkieColors.CyanAccent.copy(alpha = 0.6f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.wifiDirect.isConnected) WalkieColors.Connected
                                        else if (state.wifiDirect.isEnabled) WalkieColors.CyanAccent
                                        else WalkieColors.Highlight
                                    )
                            )
                            Text(
                                text = if (state.wifiDirect.isConnected) "Direct On" else "Wi-Fi Direct",
                                color = WalkieColors.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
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
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Channel Selector Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(18.dp),
                        ambientColor = (if (isReceiving) WalkieColors.Connected else WalkieColors.Orange).copy(alpha = 0.45f),
                        spotColor = (if (isReceiving) WalkieColors.Connected else WalkieColors.Orange).copy(alpha = 0.45f)
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onChannelCardClick),
                color = WalkieColors.GraphiteCard.copy(alpha = 0.94f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, if (isReceiving) WalkieColors.Connected else WalkieColors.Orange)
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
                                color = if (isReceiving) WalkieColors.Connected else WalkieColors.TextPrimary.copy(alpha = 0.9f),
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

            Spacer(modifier = Modifier.height(14.dp))

            // Online Count & Live Member Chips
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

                MemberChip(
                    label = "You (${state.profile.displayName})",
                    isSelf = true,
                    isSpeaking = state.isTalking,
                    onClick = onMembersClick
                )

                state.channelPeers.forEach { peer ->
                    MemberChip(
                        label = peer.name,
                        isSelf = false,
                        isSpeaking = peer.isTalking,
                        onClick = onMembersClick
                    )
                }
            }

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

            // Big Circular Orange Push-To-Talk Button + Glowing Green Ring Light when Receiving Voice!
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(292.dp)
                    .scale(if (state.isTalking || isReceiving) pulseScale else 1.0f)
            ) {
                // Outer radial halo (Bright Green when receiving voice, Orange otherwise)
                Box(
                    modifier = Modifier
                        .size(290.dp)
                        .alpha(if (isReceiving) greenGlowAlpha else 1f)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = if (isReceiving) {
                                    listOf(
                                        WalkieColors.Connected.copy(alpha = 0.75f),
                                        WalkieColors.Connected.copy(alpha = 0.28f),
                                        Color.Transparent
                                    )
                                } else {
                                    listOf(
                                        WalkieColors.Orange.copy(alpha = if (state.isTalking) 0.58f else 0.25f),
                                        Color.Transparent
                                    )
                                }
                            )
                        )
                )

                // Dedicated Glowing Green Ring Light around the sphere when receiving audio
                if (isReceiving) {
                    Box(
                        modifier = Modifier
                            .size(262.dp)
                            .alpha(greenGlowAlpha)
                            .shadow(
                                elevation = 28.dp,
                                shape = CircleShape,
                                ambientColor = WalkieColors.Connected,
                                spotColor = WalkieColors.Connected
                            )
                            .clip(CircleShape)
                            .border(
                                width = 5.dp,
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        WalkieColors.Connected,
                                        Color(0xFF8CFF9E),
                                        WalkieColors.Connected,
                                        Color(0xFF00E676),
                                        WalkieColors.Connected
                                    )
                                ),
                                shape = CircleShape
                            )
                    )
                }

                // Main Orange PTT Sphere
                Box(
                    modifier = Modifier
                        .size(244.dp)
                        .shadow(
                            elevation = if (state.isTalking) 30.dp else if (isReceiving) 24.dp else 18.dp,
                            shape = CircleShape,
                            ambientColor = if (isReceiving) WalkieColors.Connected else WalkieColors.Orange,
                            spotColor = if (isReceiving) WalkieColors.Connected else WalkieColors.Orange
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
                            width = if (isReceiving) 3.5.dp else if (state.isTalking) 4.dp else 2.5.dp,
                            color = when {
                                isReceiving -> Color(0xFF98FFAC)
                                state.isTalking -> Color.White.copy(alpha = 0.85f)
                                else -> WalkieColors.Highlight
                            },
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
                            modifier = Modifier.size(90.dp)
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

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = when {
                    state.isTalking -> "Release to listen"
                    isReceiving -> "Speaking: ${state.activeSpeakerName}"
                    else -> "Release to listen"
                },
                color = when {
                    isReceiving -> WalkieColors.Connected
                    state.isTalking -> WalkieColors.Highlight
                    else -> WalkieColors.TextSecondary
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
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
