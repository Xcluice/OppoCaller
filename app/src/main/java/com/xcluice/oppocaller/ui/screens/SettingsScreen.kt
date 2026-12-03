package com.xcluice.oppocaller.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xcluice.oppocaller.BuildConfig
import com.xcluice.oppocaller.data.AppPrefs
import com.xcluice.oppocaller.ui.theme.OppoColors

@Composable
fun SettingsScreen(
    prefs: AppPrefs,
    onBack: () -> Unit,
    onOpenSimSettings: () -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onCheckForUpdate: () -> Unit
) {
    var incomingStyle by remember { mutableStateOf(prefs.incomingCallStyle) }
    var activeDialog by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OppoColors.Black)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = OppoColors.White
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Settings",
                color = OppoColors.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        SettingsNavRow("Identification of Unknown Numbers") { activeDialog = "unknown" }
        SettingsNavRow("Reject With SMS") { activeDialog = "sms" }
        SettingsNavRow("Speed dial") { activeDialog = "speed" }
        SettingsNavRow("Answer/End calls") { activeDialog = "answer" }
        SettingsNavRow(
            title = "Incoming call style on unlocked screen",
            subtitle = incomingStyle,
            subtitleColor = OppoColors.LinkBlue
        ) { activeDialog = "style" }

        HorizontalDivider(
            color = OppoColors.Divider,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
        )

        SettingsNavRow("Call recording") { activeDialog = "recording" }
        SettingsNavRow("Block & filter") { activeDialog = "block" }

        HorizontalDivider(
            color = OppoColors.Divider,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
        )

        SettingsNavRow("Advanced settings") { activeDialog = "advanced" }

        Spacer(modifier = Modifier.height(18.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(OppoColors.CardBg)
                .clickable(onClick = onOpenSimSettings)
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Text(
                text = "You might be looking for:",
                color = OppoColors.SecondaryText,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "SIM info & settings",
                color = OppoColors.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    when (activeDialog) {
        "unknown" -> {
            var enabled by remember { mutableStateOf(prefs.identifyUnknownNumbers) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = OppoColors.ElevatedBg,
                title = { Text("Identification of Unknown Numbers", color = OppoColors.White, fontWeight = FontWeight.Bold) },
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Identify region & unknown callers", color = OppoColors.White, modifier = Modifier.weight(1f))
                        Switch(checked = enabled, onCheckedChange = {
                            enabled = it
                            prefs.identifyUnknownNumbers = it
                        })
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = null }) { Text("Done", color = OppoColors.LinkBlue) } }
            )
        }

        "style" -> {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = OppoColors.ElevatedBg,
                title = { Text("Incoming call style", color = OppoColors.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        listOf("Full screen", "Banner").forEach { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        incomingStyle = option
                                        prefs.incomingCallStyle = option
                                        activeDialog = null
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = incomingStyle == option,
                                    onClick = {
                                        incomingStyle = option
                                        prefs.incomingCallStyle = option
                                        activeDialog = null
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(option, color = OppoColors.White, fontSize = 15.sp)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel", color = OppoColors.SecondaryText) } }
            )
        }

        "sms" -> {
            var templates by remember { mutableStateOf(prefs.getRejectSmsTemplates()) }
            var newMsg by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = OppoColors.ElevatedBg,
                title = { Text("Reject With SMS", color = OppoColors.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        templates.forEachIndexed { i, msg ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(msg, color = OppoColors.White, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    templates = templates.toMutableList().also { it.removeAt(i) }
                                    prefs.saveRejectSmsTemplates(templates)
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = OppoColors.SecondaryText, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = newMsg,
                            onValueChange = { newMsg = it },
                            placeholder = { Text("Add custom reply", color = OppoColors.SecondaryText) },
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (newMsg.isNotBlank()) {
                            templates = templates + newMsg.trim()
                            prefs.saveRejectSmsTemplates(templates)
                        }
                        activeDialog = null
                    }) { Text("Save", color = OppoColors.LinkBlue) }
                }
            )
        }

        "speed" -> {
            var selectedDigit by remember { mutableIntStateOf(2) }
            var numInput by remember { mutableStateOf(prefs.getSpeedDial(2)?.second.orEmpty()) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = OppoColors.ElevatedBg,
                title = { Text("Speed dial (Keys 2–9)", color = OppoColors.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (2..9).forEach { d ->
                                FilterChip(
                                    selected = selectedDigit == d,
                                    onClick = {
                                        selectedDigit = d
                                        numInput = prefs.getSpeedDial(d)?.second.orEmpty()
                                    },
                                    label = { Text("$d") }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = numInput,
                            onValueChange = { numInput = it },
                            label = { Text("Phone number for key $selectedDigit") },
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (numInput.isBlank()) prefs.clearSpeedDial(selectedDigit)
                        else prefs.setSpeedDial(selectedDigit, numInput.trim(), numInput.trim())
                        activeDialog = null
                    }) { Text("Save", color = OppoColors.LinkBlue) }
                }
            )
        }

        "answer" -> {
            var vib by remember { mutableStateOf(prefs.vibrateOnAnswer) }
            var pwr by remember { mutableStateOf(prefs.powerButtonEndsCall) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = OppoColors.ElevatedBg,
                title = { Text("Answer/End calls", color = OppoColors.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text("Vibrate when call is answered/ended", color = OppoColors.White, modifier = Modifier.weight(1f))
                            Switch(checked = vib, onCheckedChange = { vib = it; prefs.vibrateOnAnswer = it })
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text("Press Power button to end calls", color = OppoColors.White, modifier = Modifier.weight(1f))
                            Switch(checked = pwr, onCheckedChange = { pwr = it; prefs.powerButtonEndsCall = it })
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = null }) { Text("Done", color = OppoColors.LinkBlue) } }
            )
        }

        "recording" -> {
            var recUnknown by remember { mutableStateOf(prefs.autoRecordUnknown) }
            var recAll by remember { mutableStateOf(prefs.autoRecordAll) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = OppoColors.ElevatedBg,
                title = { Text("Call recording", color = OppoColors.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text("Record unknown numbers", color = OppoColors.White, modifier = Modifier.weight(1f))
                            Switch(checked = recUnknown, onCheckedChange = { recUnknown = it; prefs.autoRecordUnknown = it })
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text("Record all calls", color = OppoColors.White, modifier = Modifier.weight(1f))
                            Switch(checked = recAll, onCheckedChange = { recAll = it; prefs.autoRecordAll = it })
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = null }) { Text("Done", color = OppoColors.LinkBlue) } }
            )
        }

        "block" -> {
            var blocked by remember { mutableStateOf(prefs.getBlockedNumbers().toList()) }
            var newBlock by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = OppoColors.ElevatedBg,
                title = { Text("Block & filter", color = OppoColors.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        if (blocked.isEmpty()) {
                            Text("No blocked numbers", color = OppoColors.SecondaryText, fontSize = 13.sp)
                        } else {
                            blocked.forEach { num ->
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                    Text(num, color = OppoColors.White)
                                    IconButton(onClick = {
                                        prefs.removeBlockedNumber(num)
                                        blocked = prefs.getBlockedNumbers().toList()
                                    }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Unblock", tint = OppoColors.MissedRed, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = newBlock,
                            onValueChange = { newBlock = it },
                            placeholder = { Text("Number to block", color = OppoColors.SecondaryText) },
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (newBlock.isNotBlank()) {
                            prefs.addBlockedNumber(newBlock)
                            blocked = prefs.getBlockedNumbers().toList()
                            newBlock = ""
                        } else {
                            activeDialog = null
                        }
                    }) { Text(if (newBlock.isNotBlank()) "Block" else "Done", color = OppoColors.LinkBlue) }
                }
            )
        }

        "advanced" -> {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = OppoColors.ElevatedBg,
                title = { Text("Advanced settings", color = OppoColors.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Set as Default Phone App",
                            color = OppoColors.LinkBlue,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().clickable {
                                activeDialog = null
                                onRequestDefaultDialer()
                            }.padding(vertical = 6.dp)
                        )
                        Text(
                            text = "Check for Updates (v${BuildConfig.VERSION_NAME})",
                            color = OppoColors.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().clickable {
                                activeDialog = null
                                onCheckForUpdate()
                            }.padding(vertical = 6.dp)
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { activeDialog = null }) { Text("Close", color = OppoColors.SecondaryText) } }
            )
        }
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String? = null,
    subtitleColor: androidx.compose.ui.graphics.Color = OppoColors.SecondaryText,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = OppoColors.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = subtitleColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = OppoColors.TertiaryText,
            modifier = Modifier.size(22.dp)
        )
    }
}
