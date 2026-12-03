package com.xcluice.oppocaller

import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.xcluice.oppocaller.data.AppPrefs
import com.xcluice.oppocaller.data.ContactPhotoStore
import com.xcluice.oppocaller.telecom.CallManager
import com.xcluice.oppocaller.ui.components.ContactAvatar
import com.xcluice.oppocaller.ui.theme.OppoCallerTheme
import com.xcluice.oppocaller.ui.theme.OppoColors
import kotlinx.coroutines.delay

class CallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        val prefs = AppPrefs(this)

        setContent {
            OppoCallerTheme {
                val activeCall by CallManager.activeCall.collectAsState()

                LaunchedEffect(activeCall) {
                    if (activeCall == null) finish()
                }

                val call = activeCall ?: return@OppoCallerTheme
                val customPhoto = remember(call.number) {
                    ContactPhotoStore.getCustomPhotoFile(this, null, call.number)
                }

                var elapsedSec by remember(call.connectTimeMillis, call.state) { mutableLongStateOf(0L) }
                var showKeypad by remember { mutableStateOf(false) }
                var showRejectSms by remember { mutableStateOf(false) }

                LaunchedEffect(call.state, call.connectTimeMillis) {
                    while (call.state == Call.STATE_ACTIVE) {
                        val base = if (call.connectTimeMillis > 0L) call.connectTimeMillis else System.currentTimeMillis()
                        elapsedSec = ((System.currentTimeMillis() - base) / 1000L).coerceAtLeast(0L)
                        delay(1000L)
                    }
                }

                val statusText = when (call.state) {
                    Call.STATE_RINGING -> "Incoming call"
                    Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling..."
                    Call.STATE_HOLDING -> "On hold"
                    Call.STATE_ACTIVE -> String.format("%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                    else -> "Ending..."
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OppoColors.Black)
                ) {
                    if (customPhoto != null) {
                        AsyncImage(
                            model = customPhoto,
                            contentDescription = call.callerName ?: call.number,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(340.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(340.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.25f), OppoColors.Black)
                                    )
                                )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(if (customPhoto != null) 210.dp else 44.dp))

                        if (customPhoto == null) {
                            ContactAvatar(
                                photoModel = null,
                                displayName = call.callerName ?: call.number,
                                size = 104.dp
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }

                        Text(
                            text = call.callerName ?: call.number,
                            color = OppoColors.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (call.callerName != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = call.number,
                                color = OppoColors.SecondaryText,
                                fontSize = 15.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = statusText,
                            color = OppoColors.SecondaryText,
                            fontSize = 15.sp
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        if (call.state == Call.STATE_RINGING) {
                            TextButton(onClick = { showRejectSms = true }) {
                                Text("Reject with SMS", color = OppoColors.SecondaryText)
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                CallActionFab(
                                    color = OppoColors.MissedRed,
                                    icon = Icons.Filled.CallEnd,
                                    label = "Decline",
                                    onClick = { CallManager.reject() }
                                )
                                CallActionFab(
                                    color = OppoColors.ActionGreen,
                                    icon = Icons.Filled.Call,
                                    label = "Answer",
                                    onClick = { CallManager.answer() }
                                )
                            }
                        } else {
                            if (showKeypad) {
                                val rows = listOf(
                                    listOf('1', '2', '3'),
                                    listOf('4', '5', '6'),
                                    listOf('7', '8', '9'),
                                    listOf('*', '0', '#')
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(OppoColors.CardBg)
                                        .padding(12.dp)
                                ) {
                                    rows.forEach { row ->
                                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                                            row.forEach { d ->
                                                TextButton(onClick = { CallManager.playDtmf(d) }) {
                                                    Text(d.toString(), color = OppoColors.White, fontSize = 22.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                InCallToggle(
                                    label = "Mute",
                                    icon = Icons.Filled.MicOff,
                                    active = call.isMuted,
                                    onClick = { CallManager.toggleMute() }
                                )
                                InCallToggle(
                                    label = "Keypad",
                                    icon = Icons.Filled.Dialpad,
                                    active = showKeypad,
                                    onClick = { showKeypad = !showKeypad }
                                )
                                InCallToggle(
                                    label = "Speaker",
                                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                                    active = call.isSpeaker,
                                    onClick = { CallManager.toggleSpeaker() }
                                )
                                InCallToggle(
                                    label = "Hold",
                                    icon = Icons.Filled.Pause,
                                    active = call.isOnHold,
                                    onClick = { CallManager.toggleHold() }
                                )
                            }

                            Spacer(modifier = Modifier.height(34.dp))

                            CallActionFab(
                                color = OppoColors.MissedRed,
                                icon = Icons.Filled.CallEnd,
                                label = "End",
                                onClick = { CallManager.disconnect() }
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                if (showRejectSms) {
                    AlertDialog(
                        onDismissRequest = { showRejectSms = false },
                        containerColor = OppoColors.ElevatedBg,
                        title = { Text("Reject With SMS", color = OppoColors.White, fontWeight = FontWeight.Bold) },
                        text = {
                            Column {
                                prefs.getRejectSmsTemplates().forEach { msg ->
                                    Text(
                                        text = msg,
                                        color = OppoColors.White,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                showRejectSms = false
                                                CallManager.reject(msg)
                                            }
                                            .padding(vertical = 12.dp)
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showRejectSms = false }) {
                                Text("Cancel", color = OppoColors.SecondaryText)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun InCallToggle(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (active) OppoColors.White else OppoColors.ElevatedBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) OppoColors.Black else OppoColors.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, color = OppoColors.SecondaryText, fontSize = 12.sp)
    }
}

@Composable
private fun CallActionFab(
    color: Color,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(color)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = OppoColors.White,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = label, color = OppoColors.SecondaryText, fontSize = 12.sp)
    }
}
