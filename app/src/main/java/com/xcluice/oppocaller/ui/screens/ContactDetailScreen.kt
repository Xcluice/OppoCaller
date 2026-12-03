package com.xcluice.oppocaller.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (hasPhoto) 300.dp else 210.dp)
                .clickable { showPhotoOptions = true }
        ) {
            if (hasPhoto) {
                AsyncImage(
                    model = contact.effectivePhotoModel,
                    contentDescription = contact.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, OppoColors.Black)
                            )
                        )
                )
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        ContactAvatar(
                            photoModel = null,
                            displayName = contact.displayName,
                            size = 104.dp
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(OppoColors.ElevatedBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = "Set contact photo",
                                tint = OppoColors.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap to set contact picture",
                        color = OppoColors.SecondaryText,
                        fontSize = 11.5.sp
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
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
                        containerColor = OppoColors.ElevatedBg
                    ) {
                        DropdownMenuItem(
                            text = { Text("Change contact picture", color = OppoColors.White) },
                            onClick = {
                                showMenu = false
                                launchPhotoPicker()
                            }
                        )
                        if (hasPhoto) {
                            DropdownMenuItem(
                                text = { Text("Remove contact picture", color = OppoColors.White) },
                                onClick = {
                                    showMenu = false
                                    onRemoveContactPhoto()
                                }
                            )
                        }
                        if (primaryNum.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Block number", color = OppoColors.MissedRed) },
                                onClick = {
                                    showMenu = false
                                    onBlockNumber(primaryNum)
                                }
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = contact.displayName,
            color = OppoColors.White,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OppoActionCircle(
                label = "Call",
                icon = Icons.Filled.Call,
                onClick = { if (primaryNum.isNotBlank()) onPlaceCall(primaryNum) }
            )
            OppoActionCircle(
                label = "Message",
                icon = Icons.AutoMirrored.Filled.Message,
                onClick = { if (primaryNum.isNotBlank()) onSendSms(primaryNum) }
            )
            OppoActionCircle(
                label = "Video",
                icon = Icons.Filled.Videocam,
                onClick = { if (primaryNum.isNotBlank()) onVideoCall(primaryNum) }
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        if (contactCallLogs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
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
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { showAllLogs = !showAllLogs }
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

        contact.phoneNumbers.forEachIndexed { idx, entry ->
            val isRecent = recentNumber != null &&
                entry.number.filter { it.isDigit() }.takeLast(10) ==
                recentNumber.filter { it.isDigit() }.takeLast(10)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlaceCall(entry.number) }
                    .padding(horizontal = 20.dp, vertical = 11.dp),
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
                            fontWeight = FontWeight.Bold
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
            Spacer(modifier = Modifier.height(8.dp))
            MessagingAppSection(
                appName = "Telegram",
                badgeColor = OppoColors.TelegramBlue,
                badgeIcon = Icons.Filled.Send,
                number = primaryNum,
                onAction = { onOpenTelegram(primaryNum) }
            )

            Spacer(modifier = Modifier.height(6.dp))

            MessagingAppSection(
                appName = "WhatsApp",
                badgeColor = OppoColors.WhatsAppGreen,
                badgeIcon = Icons.Filled.Chat,
                number = primaryNum,
                onAction = { onOpenWhatsApp(primaryNum) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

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
                    fontWeight = FontWeight.Bold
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
            title = {
                Text("Contact Picture", color = OppoColors.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text(
                        text = "Choose picture from Gallery",
                        color = OppoColors.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showPhotoOptions = false
                                launchPhotoPicker()
                            }
                            .padding(vertical = 12.dp)
                    )
                    if (hasPhoto) {
                        Text(
                            text = "Remove custom picture",
                            color = OppoColors.MissedRed,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showPhotoOptions = false
                                    onRemoveContactPhoto()
                                }
                                .padding(vertical = 12.dp)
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
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(OppoColors.ActionGreen),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = OppoColors.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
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
                fontWeight = FontWeight.Bold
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
                    tint = OppoColors.White,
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
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onAction)
                    .padding(start = 58.dp, end = 20.dp, top = 11.dp, bottom = 11.dp)
            )
        }
    }
}
