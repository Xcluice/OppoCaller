package com.xcluice.oppocaller.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(initialDialNumber) {
        if (initialDialNumber.isNotBlank()) {
            dialedNumber = initialDialNumber
            showDialpad = true
            onInitialDialConsumed()
        }
    }

    val toneGen = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 55) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose { toneGen?.release() }
    }

    val t9Matches = remember(dialedNumber, contacts) {
        if (dialedNumber.isBlank()) emptyList()
        else {
            val digits = dialedNumber.filter { it.isDigit() }
            contacts.filter { c ->
                (digits.isNotEmpty() && c.phoneNumbers.any { it.number.filter { ch -> ch.isDigit() }.contains(digits) }) ||
                    matchesT9(c.displayName, dialedNumber)
            }.take(5)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OppoColors.Black)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar with 3-dot overflow menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 4.dp, end = 6.dp),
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
                        containerColor = OppoColors.ElevatedBg,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Settings", color = OppoColors.White, fontSize = 15.sp) },
                            onClick = {
                                showMenu = false
                                onOpenSettings()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Set as default phone app", color = OppoColors.White, fontSize = 15.sp) },
                            onClick = {
                                showMenu = false
                                onRequestDefaultDialer()
                            }
                        )
                    }
                }
            }

            // Large bold "Calls" header matching OPPO ColorOS
            Text(
                text = "Calls",
                color = OppoColors.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.padding(start = 20.dp, top = 2.dp, bottom = 12.dp)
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
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(callLogs, key = { it.id }) { item ->
                        CallLogRow(
                            item = item,
                            onRowClick = { onPlaceCall(item.number) },
                            onRowLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                actionTarget = item
                            },
                            onInfoClick = { onOpenContactDetail(item) }
                        )
                    }
                }
            }
        }

        // Slate-blue Dialpad FAB matching OPPO screenshot
        AnimatedVisibility(
            visible = !showDialpad,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp)
        ) {
            FloatingActionButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showDialpad = true
                },
                shape = CircleShape,
                containerColor = OppoColors.FabSlateBlue,
                contentColor = OppoColors.PureWhite,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier.size(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Dialpad,
                    contentDescription = "Open dialpad",
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Scrim behind dialpad so tapping outside closes dialpad instead of accidentally calling a row
        AnimatedVisibility(
            visible = showDialpad,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showDialpad = false }
            )
        }

        // OPPO-style T9 Dialpad Bottom Sheet
        AnimatedVisibility(
            visible = showDialpad,
            enter = slideInVertically(tween(220)) { it },
            exit = slideOutVertically(tween(180)) { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            OppoDialpadOverlay(
                dialedNumber = dialedNumber,
                t9Matches = t9Matches,
                onDigit = { digit ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    dialedNumber += digit
                    playDtmfTone(toneGen, digit)
                },
                onLongPressDigit = { digit ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    val d = digit.digitToIntOrNull()
                    if (d != null && d in 2..9) {
                        prefs.getSpeedDial(d)?.let { (_, num) -> onPlaceCall(num) }
                    } else if (digit == '0') {
                        dialedNumber += '+'
                    }
                },
                onBackspace = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (dialedNumber.isNotEmpty()) dialedNumber = dialedNumber.dropLast(1)
                },
                onClear = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    dialedNumber = ""
                },
                onCall = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = log.name ?: log.number,
                    color = OppoColors.PureWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column {
                    DialogActionRow("Call ${log.number}") {
                        actionTarget = null
                        onPlaceCall(log.number)
                    }
                    DialogActionRow("View contact details") {
                        actionTarget = null
                        onOpenContactDetail(log)
                    }
                    DialogActionRow("Block number") {
                        prefs.addBlockedNumber(log.number)
                        actionTarget = null
                    }
                    DialogActionRow("Delete from call log", textColor = OppoColors.MissedRed) {
                        onDeleteCallLog(log.id)
                        actionTarget = null
                    }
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

@Composable
private fun DialogActionRow(
    text: String,
    textColor: Color = OppoColors.White,
    onClick: () -> Unit
) {
    Text(
        text = text,
        color = textColor,
        fontSize = 15.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 13.dp)
    )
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
            .combinedClickable(
                onClick = onRowClick,
                onLongClick = onRowLongClick
            )
            .padding(start = 16.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = arrowIcon,
            contentDescription = item.direction.name,
            tint = arrowTint,
            modifier = Modifier.size(15.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name ?: item.number,
                color = titleColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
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

        // Generous 44dp touch target so tapping 'i' NEVER accidentally calls the contact
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onInfoClick),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(21.dp)
                    .border(1.2.dp, OppoColors.White.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "i",
                    color = OppoColors.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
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

    Surface(
        color = OppoColors.DialpadBg,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 14.dp)
        ) {
            // Subtle drag handle pill
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 8.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(OppoColors.TertiaryText.copy(alpha = 0.6f))
            )

            if (t9Matches.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 156.dp)
                        .padding(horizontal = 12.dp)
                ) {
                    items(t9Matches, key = { it.id }) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectMatch(contact) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ContactAvatar(
                                photoModel = contact.effectivePhotoModel,
                                displayName = contact.displayName,
                                size = 36.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.displayName,
                                    color = OppoColors.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
                HorizontalDivider(color = OppoColors.Divider, modifier = Modifier.padding(vertical = 4.dp))
            }

            if (dialedNumber.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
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
                        color = OppoColors.PureWhite,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    )
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }

            keys.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 2.dp),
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
                IconButton(
                    onClick = onHide,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardHide,
                        contentDescription = "Hide keypad",
                        tint = OppoColors.SecondaryText,
                        modifier = Modifier.size(25.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(OppoColors.ActionGreen)
                        .clickable(onClick = onCall),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = "Call",
                        tint = OppoColors.PureWhite,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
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
                        modifier = Modifier.size(23.dp)
                    )
                }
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
    Box(
        modifier = modifier
            .height(58.dp)
            .padding(horizontal = 4.dp)
            .clip(CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = digit.toString(),
                color = OppoColors.PureWhite,
                fontSize = 27.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 30.sp
            )
            if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    color = OppoColors.SecondaryText,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.sp,
                    lineHeight = 11.sp
                )
            }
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
    runCatching { toneGen?.startTone(tone, 80) }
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
