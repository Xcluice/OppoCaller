package com.xcluice.oppocaller.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xcluice.oppocaller.data.CallDirection
import com.xcluice.oppocaller.data.CallLogItem
import com.xcluice.oppocaller.data.ContactItem
import com.xcluice.oppocaller.ui.components.ContactAvatar
import com.xcluice.oppocaller.ui.components.Formatters
import com.xcluice.oppocaller.ui.components.HdBadge
import com.xcluice.oppocaller.ui.components.VoLteBadge
import com.xcluice.oppocaller.ui.theme.OppoColors

@Composable
fun ContactDetailScreen(
    contact: ContactItem,
    contactCallLogs: List<CallLogItem>,
    onBack: () -> Unit,
    onToggleStar: (Boolean) -> Unit,
    onEditContact: () -> Unit,
    onSetContactPhoto: (Uri) -> Unit,
    onRemoveContactPhoto: () -> Unit,
    onPlaceCall: (String) -> Unit,
    onSendSms: (String) -> Unit,
    onVideoCall: (String) -> Unit,
    onOpenWhatsApp: (String) -> Unit,
    onOpenTelegram: (String) -> Unit,
    onBlockNumber: (String) -> Unit
) {
    var showAllLogs by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showPhotoOptions by remember { mutableStateOf(false) }
    var isStarred by remember(contact.id, contact.isStarred) { mutableStateOf(contact.isStarred) }
    val haptics = LocalHapticFeedback.current

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSetContactPhoto(uri)
    }

    val launchPhotoPicker = {
        photoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val primaryNum = contact.primaryNumber
    val recentNumber = contactCallLogs.firstOrNull()?.number
    val visibleLogs = if (showAllLogs) contactCallLogs else contactCallLogs.take(3)
    val hasPhoto = contact.effectivePhotoModel != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OppoColors.Black)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 28.dp)
    ) {
        // Top action bar: Back, Star, Edit, Overflow (100% OPPO Contact Detail)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = OppoColors.White
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (contact.id > 0L) {
                IconButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isStarred = !isStarred
                    onToggleStar(isStarred)
                }) {
                    Icon(
                        imageVector = if (isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (isStarred) OppoColors.StarYellow else OppoColors.White
                    )
                }
                IconButton(onClick = onEditContact) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit contact",
                        tint = OppoColors.White
                    )
                }
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "More",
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
                        text = { Text("Change contact picture", color = OppoColors.White, fontSize = 15.sp) },
                        onClick = {
                            showMenu = false
                            launchPhotoPicker()
                        }
                    )
                    if (hasPhoto) {
                        DropdownMenuItem(
                            text = { Text("Remove contact picture", color = OppoColors.White, fontSize = 15.sp) },
                            onClick = {
                                showMenu = false
                                onRemoveContactPhoto()
                            }
                        )
                    }
                    if (primaryNum.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text("Block number", color = OppoColors.MissedRed, fontSize = 15.sp) },
                            onClick = {
                                showMenu = false
                                onBlockNumber(primaryNum)
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Centered circular contact picture right at the top — 100% matching OPPO Contact Detail
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                ContactAvatar(
                    photoModel = contact.effectivePhotoModel,
                    displayName = contact.displayName,
                    size = 104.dp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showPhotoOptions = true
                        }
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(OppoColors.ElevatedBg)
                        .border(1.5.dp, OppoColors.Black, CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showPhotoOptions = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = "Set contact picture",
                        tint = OppoColors.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Bold Contact Name
        Text(
            text = contact.displayName,
            color = OppoColors.PureWhite,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        )

        Spacer(modifier = Modifier.height(22.dp))

        // 3 OPPO Green Circular Action Buttons: Call, Message, Video (clean circular ripples)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OppoActionCircle(
                label = "Call",
                icon = Icons.Filled.Call,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (primaryNum.isNotBlank()) onPlaceCall(primaryNum)
                }
            )
            OppoActionCircle(
                label = "Message",
                icon = Icons.AutoMirrored.Filled.Message,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (primaryNum.isNotBlank()) onSendSms(primaryNum)
                }
            )
            OppoActionCircle(
                label = "Video",
                icon = Icons.Filled.Videocam,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (primaryNum.isNotBlank()) onVideoCall(primaryNum)
                }
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        // CALL LOGS Section
        if (contactCallLogs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CALL LOGS",
                    color = OppoColors.SecondaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.6.sp
                )
                if (contactCallLogs.size > 3) {
                    Text(
                        text = if (showAllLogs) "Show less" else "View all",
                        color = OppoColors.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAllLogs = !showAllLogs }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            visibleLogs.forEach { log ->
                ContactDetailCallLogRow(log = log)
            }

            HorizontalDivider(
                color = OppoColors.Divider,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
            )
        }

        // Phone Numbers List
        contact.phoneNumbers.forEachIndexed { idx, entry ->
            val isRecent = recentNumber != null &&
                entry.number.filter { it.isDigit() }.takeLast(10) ==
                recentNumber.filter { it.isDigit() }.takeLast(10)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlaceCall(entry.number) }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (idx == 0) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = null,
                        tint = OppoColors.White,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = entry.number,
                            color = OppoColors.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (isRecent) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(OppoColors.BadgeBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Recent",
                                    color = OppoColors.SecondaryText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${entry.label}  |  ${entry.region}",
                        color = OppoColors.SecondaryText,
                        fontSize = 12.5.sp
                    )
                }
            }
        }

        if (primaryNum.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            MessagingAppSection(
                appName = "Telegram",
                badgeColor = OppoColors.TelegramBlue,
                badgeIcon = Icons.Filled.Send,
                number = primaryNum,
                onAction = { onOpenTelegram(primaryNum) }
            )

            Spacer(modifier = Modifier.height(4.dp))

            MessagingAppSection(
                appName = "WhatsApp",
                badgeColor = OppoColors.WhatsAppGreen,
                badgeIcon = Icons.Filled.Chat,
                number = primaryNum,
                onAction = { onOpenWhatsApp(primaryNum) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Save location row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Save,
                contentDescription = "Save location",
                tint = OppoColors.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(18.dp))
            Column {
                Text(
                    text = contact.saveLocations.joinToString(", "),
                    color = OppoColors.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Save location",
                    color = OppoColors.SecondaryText,
                    fontSize = 12.sp
                )
            }
        }
    }

    if (showPhotoOptions) {
        AlertDialog(
            onDismissRequest = { showPhotoOptions = false },
            containerColor = OppoColors.ElevatedBg,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("Contact Picture", color = OppoColors.PureWhite, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            },
            text = {
                Column {
                    Text(
                        text = "Choose picture from Gallery",
                        color = OppoColors.White,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showPhotoOptions = false
                                launchPhotoPicker()
                            }
                            .padding(horizontal = 6.dp, vertical = 13.dp)
                    )
                    if (hasPhoto) {
                        Text(
                            text = "Remove custom picture",
                            color = OppoColors.MissedRed,
                            fontSize = 15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    showPhotoOptions = false
                                    onRemoveContactPhoto()
                                }
                                .padding(horizontal = 6.dp, vertical = 13.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPhotoOptions = false }) {
                    Text("Cancel", color = OppoColors.SecondaryText)
                }
            }
        )
    }
}

@Composable
private fun OppoActionCircle(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(OppoColors.ActionGreen)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = OppoColors.PureWhite,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = label,
            color = OppoColors.SecondaryText,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun ContactDetailCallLogRow(log: CallLogItem) {
    val typeLabel = when (log.direction) {
        CallDirection.OUTGOING -> "Outgoing"
        CallDirection.INCOMING -> "Incoming"
        CallDirection.MISSED -> "Missed"
        CallDirection.REJECTED -> "Rejected"
        CallDirection.BLOCKED -> "Blocked"
    }
    val durText = Formatters.formatDuration(log.durationSec)
    val rightText = if (durText.isNotEmpty()) "$typeLabel  $durText" else typeLabel
    val arrowIcon = when (log.direction) {
        CallDirection.OUTGOING -> Icons.Filled.NorthEast
        CallDirection.BLOCKED -> Icons.Filled.Block
        else -> Icons.Filled.SouthWest
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = Formatters.formatDetailDateTime(log.dateMillis),
                color = OppoColors.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = arrowIcon,
                    contentDescription = null,
                    tint = if (log.direction == CallDirection.MISSED) OppoColors.MissedRed else OppoColors.TertiaryText,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (log.isVoLte) VoLteBadge()
                if (log.isHd) HdBadge()
                Text(
                    text = log.number,
                    color = OppoColors.SecondaryText,
                    fontSize = 12.sp
                )
            }
        }
        Text(
            text = rightText,
            color = if (log.direction == CallDirection.MISSED) OppoColors.MissedRed else OppoColors.SecondaryText,
            fontSize = 12.5.sp
        )
    }
}

@Composable
private fun MessagingAppSection(
    appName: String,
    badgeColor: Color,
    badgeIcon: ImageVector,
    number: String,
    onAction: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = appName,
                    tint = OppoColors.PureWhite,
                    modifier = Modifier.size(12.dp)
                )
            }
            Spacer(modifier = Modifier.width(18.dp))
            Text(
                text = appName,
                color = OppoColors.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium
            )
        }

        listOf("Message $number", "Voice call $number", "Video call $number").forEach { label ->
            Text(
                text = label,
                color = OppoColors.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onAction)
                    .padding(start = 58.dp, end = 20.dp, top = 12.dp, bottom = 12.dp)
            )
        }
    }
}
