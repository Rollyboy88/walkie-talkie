package com.rollyboy.walkietalkie.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rollyboy.walkietalkie.R
import com.rollyboy.walkietalkie.ui.theme.WalkieColors

@Composable
fun ProfileSetupScreen(
    initialId: String,
    onGenerateId: () -> String,
    onComplete: (name: String, id: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var radioId by remember(initialId) { mutableStateOf(initialId) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(WalkieColors.Highlight, WalkieColors.Orange, WalkieColors.OrangeDeep)
                        )
                    )
                    .border(2.dp, WalkieColors.Highlight, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_microphone),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Create Your Radio Profile",
                color = WalkieColors.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Everyone on your channel will see your Name & Radio ID.",
                color = WalkieColors.TextSecondary,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = WalkieColors.GraphiteCard.copy(alpha = 0.94f),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.2.dp, WalkieColors.Orange.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            errorMsg = null
                        },
                        label = { Text("Your Name") },
                        placeholder = { Text("e.g. Aman, Arun", color = WalkieColors.TextSecondary.copy(alpha = 0.5f)) },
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
                            Text(
                                text = "Radio ID",
                                color = WalkieColors.TextSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = radioId,
                                color = WalkieColors.Cyan,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(onClick = { radioId = onGenerateId() }) {
                            Text("New ID", color = WalkieColors.Highlight, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (errorMsg != null) {
                        Text(text = errorMsg!!, color = WalkieColors.Highlight, fontSize = 13.sp)
                    }

                    Button(
                        onClick = {
                            if (name.trim().length < 2) {
                                errorMsg = "Enter your name (at least 2 letters)"
                            } else {
                                onComplete(name.trim(), radioId)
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
                        Text("Join Walkie Talkie", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
