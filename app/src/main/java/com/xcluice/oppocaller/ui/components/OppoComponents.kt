package com.xcluice.oppocaller.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.xcluice.oppocaller.data.UpdateInfo
import com.xcluice.oppocaller.ui.theme.OppoColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun VoLteBadge(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(end = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Vo",
            color = OppoColors.SecondaryText,
            fontSize = 6.5.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 6.5.sp
        )
        Text(
            text = "LTE",
            color = OppoColors.SecondaryText,
            fontSize = 6.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 6.sp
        )
    }
}

@Composable
fun HdBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(end = 4.dp)
            .border(0.8.dp, OppoColors.SecondaryText, RoundedCornerShape(2.5.dp))
            .padding(horizontal = 2.5.dp, vertical = 0.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "HD",
            color = OppoColors.SecondaryText,
            fontSize = 7.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 8.sp
        )
    }
}

@Composable
fun ContactAvatar(
    photoModel: Any?,
    displayName: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val bgColor = OppoColors.avatarColorFor(displayName)
    val firstLetter = displayName.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar()

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        if (photoModel != null) {
            AsyncImage(
                model = photoModel,
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (firstLetter != null) {
            Text(
                text = firstLetter.toString(),
                color = OppoColors.PureWhite,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.SemiBold
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = displayName,
                tint = OppoColors.PureWhite,
                modifier = Modifier.size(size * 0.56f)
            )
        }
    }
}

@Composable
fun OppoBottomBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    Surface(
        color = OppoColors.BottomBarBg,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomTabItem(
                label = "Calls",
                selected = selectedTab == 0,
                selectedIcon = Icons.Filled.Call,
                unselectedIcon = Icons.Outlined.Call,
                onClick = { onSelectTab(0) },
                modifier = Modifier.weight(1f)
            )
            BottomTabItem(
                label = "Contacts",
                selected = selectedTab == 1,
                selectedIcon = Icons.Filled.Contacts,
                unselectedIcon = Icons.Outlined.Contacts,
                onClick = { onSelectTab(1) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BottomTabItem(
    label: String,
    selected: Boolean,
    selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) OppoColors.PureWhite else OppoColors.SecondaryText
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
fun ForceUpdateDialog(
    updateInfo: UpdateInfo,
    onUpdateClick: () -> Unit
) {
    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(OppoColors.ElevatedBg)
                .padding(22.dp)
        ) {
            Text(
                text = "Update Available",
                color = OppoColors.PureWhite,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Version ${updateInfo.latestVersion} is ready to install",
                color = OppoColors.SecondaryText,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(OppoColors.CardBg)
                    .padding(14.dp)
            ) {
                Text(
                    text = "What's new",
                    color = OppoColors.PureWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = updateInfo.releaseNotes.trim(),
                    color = OppoColors.SecondaryText,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onUpdateClick,
                colors = ButtonDefaults.buttonColors(containerColor = OppoColors.ActionGreen),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text(
                    text = "Download Update",
                    color = OppoColors.PureWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

object Formatters {
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("dd/MM/yy", Locale.getDefault())
    private val detailFormat = SimpleDateFormat("dd/MM/yy hh:mm a", Locale.getDefault())

    fun formatCallListTime(dateMillis: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = dateMillis }
        val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
        val dayDiff = now.get(Calendar.DAY_OF_YEAR) - then.get(Calendar.DAY_OF_YEAR)
        return when {
            sameYear && dayDiff == 0 -> timeFormat.format(Date(dateMillis)).lowercase()
            sameYear && dayDiff == 1 -> "Yesterday"
            else -> dateFormat.format(Date(dateMillis))
        }
    }

    fun formatDetailDateTime(dateMillis: Long): String =
        detailFormat.format(Date(dateMillis)).lowercase()

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return ""
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return buildString {
            if (hrs > 0) append("$hrs h ")
            if (mins > 0) append("$mins min ")
            if (secs > 0 || (hrs == 0L && mins == 0L)) append("$secs s")
        }.trim()
    }
}
