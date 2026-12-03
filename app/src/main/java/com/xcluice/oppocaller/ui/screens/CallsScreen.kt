package com.xcluice.oppocaller.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xcluice.oppocaller.data.AppPrefs
import com.xcluice.oppocaller.data.CallDirection
import com.xcluice.oppocaller.data.CallLogItem
import com.xcluice.oppocaller.data.ContactItem
import com.xcluice.oppocaller.ui.components.ContactAvatar
import com.xcluice.oppocaller.ui.components.Formatters
import com.xcluice.oppocaller.ui.components.HdBadge
import com.xcluice.oppocaller.ui.components.VoLteBadge
import com.xcluice.oppocaller.ui.theme.OppoColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallsScreen(
    callLogs: List<CallLogItem>,
    contacts: List<ContactItem>,
    prefs: AppPrefs,
    initialDialNumber: String,
    onInitialDialConsumed: () -> Unit,
    onPlaceCall: (String) -> Unit,
    onOpenContactDetail: (CallLogItem) -> Unit,
    onOpenSettings: () -> Unit,
    onDeleteCallLog: (Long) -> Unit,
    onAddContactWithNumber: (String) -> Unit,
    onRequestDefaultDialer: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    var showDialpad by remember { mutableStateOf(false) }
    var dialedNumber by remember { mutableStateOf("") }
    var actionTarget by remember { mutableStateOf<CallLogItem?>(null) }

    LaunchedEffect(initialDialNumber) {
        if (initialDialNumber.isNotBlank()) {
            dialedNumber = initialDialNumber
            showDialpad = true
            onInitialDialConsumed()
        }
    }

    val toneGen = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 65) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose { toneGen?.release() }
    }

    val t9Matches = remember(dialedNumber, contacts) {
        if (dialedNumber.isBlank()) emptyList()
        else contacts.filter { c ->
            c.phoneNumbers.any { it.number.filter { ch -> ch.isDigit() }.contains(dialedNumber.filter { ch -> ch.isDigit() }) } ||
                matchesT9(c.displayName, dialedNumber)
        }.take(6)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OppoColors.Black)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "More options",
                            tint = OppoColors.White
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        containerColor = OppoColors.ElevatedBg
                    ) {
                        DropdownMenuItem(
                            text = { Text("Settings", color = OppoColors.White) },
                            onClick = {
                                showMenu = false
                                onOpenSettings()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Set as default phone app", color = OppoColors.White) },
                            onClick = {
                                showMenu = false
                                onRequestDefaultDialer()
                            }
                        )
                    }
                }
            }

            Text(
                text = "Calls",
                color = OppoColors.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, bottom = 14.dp)
            )

            if (callLogs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No recent calls",
                        color = OppoColors.SecondaryText,
                        fontSize = 15.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 92.dp)
                ) {
                    items(callLogs, key = { it.id }) { item ->
                        CallLogRow(
                            item = item,
                            onRowClick = { onPlaceCall(item.number) },
                            onRowLongClick = { actionTarget = item },
                            onInfoClick = { onOpenContactDetail(item) }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !showDialpad,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp)
        ) {
            FloatingActionButton(
                onClick = { showDialpad = true },
                shape = CircleShape,
                containerColor = OppoColors.FabSlateBlue,
                contentColor = OppoColors.White,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Dialpad,
                    contentDescription = "Open dialpad",
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = showDialpad,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            OppoDialpadOverlay(
                dialedNumber = dialedNumber,
                t9Matches = t9Matches,
                onDigit = { digit ->
                    dialedNumber += digit
                    playDtmfTone(toneGen, digit)
                },
                onLongPressDigit = { digit ->
                    val d = digit.digitToIntOrNull()
                    if (d != null && d in 2..9) {
                        prefs.getSpeedDial(d)?.let { (_, num) -> onPlaceCall(num) }
                    } else if (digit == '0') {
                        dialedNumber += '+'
                    }
                },
                onBackspace = {
                    if (dialedNumber.isNotEmpty()) dialedNumber = dialedNumber.dropLast(1)
                },
                onClear = { dialedNumber = "" },
                onCall = {
                    if (dialedNumber.isNotBlank()) {
                        onPlaceCall(dialedNumber)
                    } else if (callLogs.isNotEmpty()) {
                        dialedNumber = callLogs.first().number
                    }
                },
                onHide = { showDialpad = false },
                onAddContact = { onAddContactWithNumber(dialedNumber) },
                onSelectMatch = { contact -> onPlaceCall(contact.primaryNumber) }
            )
        }
    }

    actionTarget?.let { log ->
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            containerColor = OppoColors.ElevatedBg,
            title = {
                Text(
                    text = log.name ?: log.number,
                    color = OppoColors.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Call ${log.number}",
                        color = OppoColors.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                actionTarget = null
                                onPlaceCall(log.number)
                            }
                            .padding(vertical = 12.dp)
                    )
                    Text(
                        text = "Block number",
                        color = OppoColors.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                prefs.addBlockedNumber(log.number)
                                actionTarget = null
                            }
                            .padding(vertical = 12.dp)
                    )
                    Text(
                        text = "Delete from call log",
                        color = OppoColors.MissedRed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDeleteCallLog(log.id)
                                actionTarget = null
                            }
                            .padding(vertical = 12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { actionTarget = null }) {
                    Text("Cancel", color = OppoColors.SecondaryText)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallLogRow(
    item: CallLogItem,
    onRowClick: () -> Unit,
    onRowLongClick: () -> Unit,
    onInfoClick: () -> Unit
) {
    val isMissed = item.direction == CallDirection.MISSED
    val titleColor = if (isMissed) OppoColors.MissedRed else OppoColors.White
    val arrowIcon = when (item.direction) {
        CallDirection.OUTGOING -> Icons.Filled.NorthEast
        CallDirection.BLOCKED -> Icons.Filled.Block
        else -> Icons.Filled.SouthWest
    }
    val arrowTint = if (isMissed) OppoColors.MissedRed else OppoColors.TertiaryText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onRowClick, onLongClick = onRowLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = arrowIcon,
            contentDescription = item.direction.name,
            tint = arrowTint,
            modifier = Modifier
                .size(16.dp)
                .padding(top = 1.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name ?: item.number,
                color = titleColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.isVoLte) VoLteBadge()
                if (item.isHd) HdBadge()
                Text(
                    text = if (item.name != null) item.number else (item.location ?: "Mobile"),
                    color = OppoColors.SecondaryText,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = Formatters.formatCallListTime(item.dateMillis),
            color = OppoColors.SecondaryText,
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .border(1.3.dp, OppoColors.White.copy(alpha = 0.85f), CircleShape)
                .clickable(onClick = onInfoClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "i",
                color = OppoColors.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OppoDialpadOverlay(
    dialedNumber: String,
    t9Matches: List<ContactItem>,
    onDigit: (Char) -> Unit,
    onLongPressDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCall: () -> Unit,
    onHide: () -> Unit,
    onAddContact: () -> Unit,
    onSelectMatch: (ContactItem) -> Unit
) {
    val keys = listOf(
        listOf('1' to "∞", '2' to "ABC", '3' to "DEF"),
        listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
        listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ"),
        listOf('*' to "", '0' to "+", '#' to "")
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(OppoColors.CardBg)
            .padding(top = 10.dp, bottom = 14.dp)
    ) {
        if (t9Matches.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 150.dp)
                    .padding(horizontal = 16.dp)
            ) {
                items(t9Matches, key = { it.id }) { contact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectMatch(contact) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ContactAvatar(
                            photoModel = contact.effectivePhotoModel,
                            displayName = contact.displayName,
                            size = 34.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = contact.displayName,
                                color = OppoColors.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = contact.primaryNumber,
                                color = OppoColors.SecondaryText,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = OppoColors.Divider)
        }

        if (dialedNumber.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onAddContact) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = "Add contact",
                        tint = OppoColors.FabSlateBlue
                    )
                }
                Text(
                    text = dialedNumber,
                    color = OppoColors.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
            }
        }

        keys.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { (digit, sub) ->
                    DialKeyButton(
                        digit = digit,
                        letters = sub,
                        onClick = { onDigit(digit) },
                        onLongClick = { onLongPressDigit(digit) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onHide) {
                Icon(
                    imageVector = Icons.Filled.KeyboardHide,
                    contentDescription = "Hide keypad",
                    tint = OppoColors.SecondaryText,
                    modifier = Modifier.size(26.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(OppoColors.ActionGreen)
                    .clickable(onClick = onCall),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = "Call",
                    tint = OppoColors.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = onBackspace,
                        onLongClick = onClear
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Delete",
                    tint = OppoColors.SecondaryText,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialKeyButton(
    digit: Char,
    letters: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = digit.toString(),
            color = OppoColors.White,
            fontSize = 27.sp,
            fontWeight = FontWeight.Medium
        )
        if (letters.isNotEmpty()) {
            Text(
                text = letters,
                color = OppoColors.SecondaryText,
                fontSize = 10.sp,
                letterSpacing = 1.sp
            )
        }
    }
}

private fun playDtmfTone(toneGen: ToneGenerator?, digit: Char) {
    val tone = when (digit) {
        '0' -> ToneGenerator.TONE_DTMF_0
        '1' -> ToneGenerator.TONE_DTMF_1
        '2' -> ToneGenerator.TONE_DTMF_2
        '3' -> ToneGenerator.TONE_DTMF_3
        '4' -> ToneGenerator.TONE_DTMF_4
        '5' -> ToneGenerator.TONE_DTMF_5
        '6' -> ToneGenerator.TONE_DTMF_6
        '7' -> ToneGenerator.TONE_DTMF_7
        '8' -> ToneGenerator.TONE_DTMF_8
        '9' -> ToneGenerator.TONE_DTMF_9
        '*' -> ToneGenerator.TONE_DTMF_S
        '#' -> ToneGenerator.TONE_DTMF_P
        else -> return
    }
    runCatching { toneGen?.startTone(tone, 90) }
}

private fun matchesT9(name: String, query: String): Boolean {
    val digits = query.filter { it.isDigit() }
    if (digits.isEmpty()) return false
    val mapped = name.lowercase().mapNotNull { ch ->
        when (ch) {
            in 'a'..'c' -> '2'
            in 'd'..'f' -> '3'
            in 'g'..'i' -> '4'
            in 'j'..'l' -> '5'
            in 'm'..'o' -> '6'
            in 'p'..'s' -> '7'
            in 't'..'v' -> '8'
            in 'w'..'z' -> '9'
            else -> null
        }
    }.joinToString("")
    return mapped.contains(digits)
}
