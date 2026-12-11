package com.rollyboy.walkietalkie

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rollyboy.walkietalkie.ui.ChannelsSheet
import com.rollyboy.walkietalkie.ui.MembersSheet
import com.rollyboy.walkietalkie.ui.ProfileSettingsScreen
import com.rollyboy.walkietalkie.ui.ProfileSetupScreen
import com.rollyboy.walkietalkie.ui.WalkieTalkieScreen
import com.rollyboy.walkietalkie.ui.WalkieViewModel
import com.rollyboy.walkietalkie.ui.WifiDirectSheet
import com.rollyboy.walkietalkie.ui.theme.WalkieTalkieTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            WalkieTalkieTheme {
                val vm: WalkieViewModel = viewModel()
                val state by vm.uiState.collectAsState()

                val permissionsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { _ ->
                    vm.ensureServiceRunning()
                    vm.refreshDirectDiscovery()
                }

                LaunchedEffect(state.profile.isConfigured) {
                    if (state.profile.isConfigured) {
                        vm.ensureServiceRunning()
                        if (!vm.hasMicPermission() || !vm.hasP2pPermission()) {
                            permissionsLauncher.launch(vm.requiredRuntimePermissions())
                        }
                    }
                }

                when {
                    !state.profile.isConfigured -> {
                        ProfileSetupScreen(
                            initialId = state.profile.userId,
                            onGenerateId = { vm.generateUserId() },
                            onComplete = { name, id ->
                                vm.saveProfile(name, id, state.profile.rogerBeep)
                                permissionsLauncher.launch(vm.requiredRuntimePermissions())
                            }
                        )
                    }
                    state.showSettings -> {
                        BackHandler { vm.closeSettings() }
                        ProfileSettingsScreen(
                            profile = state.profile,
                            localIpSummary = state.localIpSummary,
                            onGenerateId = { vm.generateUserId() },
                            onSave = { name, id, beep -> vm.saveProfile(name, id, beep) },
                            onBack = { vm.closeSettings() }
                        )
                    }
                    else -> {
                        WalkieTalkieScreen(
                            state = state,
                            onSettingsClick = { vm.openSettings() },
                            onChannelCardClick = { vm.openChannelsSheet() },
                            onMembersClick = { vm.openMembersSheet() },
                            onDirectClick = { vm.openDirectSheet() },
                            onTalkPressStart = {
                                if (!vm.hasMicPermission()) {
                                    permissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                } else {
                                    vm.startTalking()
                                }
                            },
                            onTalkPressRelease = { vm.stopTalking() },
                            onChannelsClick = { vm.openChannelsSheet() },
                            onSpeakerClick = { vm.toggleSpeaker() },
                            onDismissStatusMessage = { vm.dismissStatusMessage() }
                        )

                        if (state.showMembersSheet) {
                            MembersSheet(
                                state = state,
                                onDismiss = { vm.closeMembersSheet() }
                            )
                        }

                        if (state.showChannelsSheet) {
                            ChannelsSheet(
                                state = state,
                                onSelectChannel = { ch -> vm.selectChannel(ch) },
                                onDismiss = { vm.closeChannelsSheet() }
                            )
                        }

                        if (state.showDirectSheet) {
                            WifiDirectSheet(
                                state = state,
                                hasP2pPermission = vm.hasP2pPermission(),
                                onRequestPermission = {
                                    permissionsLauncher.launch(vm.requiredRuntimePermissions())
                                },
                                onScan = { vm.refreshDirectDiscovery() },
                                onConnectPeer = { addr -> vm.connectDirectPeer(addr) },
                                onDisconnect = { vm.disconnectDirectGroup() },
                                onDismiss = { vm.closeDirectSheet() }
                            )
                        }
                    }
                }
            }
        }
    }
}
