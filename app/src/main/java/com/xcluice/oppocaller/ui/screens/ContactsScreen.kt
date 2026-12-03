package com.xcluice.oppocaller.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xcluice.oppocaller.data.ContactItem
import com.xcluice.oppocaller.ui.components.ContactAvatar
import com.xcluice.oppocaller.ui.theme.OppoColors
import kotlinx.coroutines.launch

@Composable
fun ContactsScreen(
    contacts: List<ContactItem>,
    onSelectContact: (ContactItem) -> Unit,
    onAddContact: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit
) {
    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var activeIndexChar by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val filtered = remember(contacts, searchQuery) {
        if (searchQuery.isBlank()) contacts
        else contacts.filter { c ->
            c.displayName.contains(searchQuery, ignoreCase = true) ||
                c.phoneNumbers.any { it.number.contains(searchQuery, ignoreCase = true) }
        }
    }

    val favorites = remember(filtered) { filtered.filter { it.isStarred } }

    val grouped = remember(filtered) {
        val map = LinkedHashMap<String, MutableList<ContactItem>>()
        filtered.forEach { c ->
            val first = c.displayName.trim().firstOrNull()
            val key = when {
                first == null -> "#"
                first.isLetter() && first in 'A'..'Z' -> first.toString()
                first.isLetter() && first in 'a'..'z' -> first.uppercaseChar().toString()
                first.isDigit() -> "#"
                else -> "..."
            }
            map.getOrPut(key) { mutableListOf() }.add(c)
        }
        val ordered = LinkedHashMap<String, List<ContactItem>>()
        map["..."]?.let { ordered["..."] = it }
        ('A'..'Z').forEach { ch ->
            map[ch.toString()]?.let { ordered[ch.toString()] = it }
        }
        map["#"]?.let { ordered["#"] = it }
        ordered
    }

    val sectionPositions = remember(favorites, grouped, isSearching) {
        val pos = HashMap<String, Int>()
        var idx = if (isSearching) 0 else 2
        if (favorites.isNotEmpty()) {
            pos["☆"] = idx
            idx += 1 + favorites.size
        }
        grouped.forEach { (section, list) ->
            pos[section] = idx
            idx += 1 + list.size
        }
        pos
    }

    val indexRail = remember {
        listOf("☆", "...") + ('A'..'Z').map { it.toString() } + listOf("#")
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSearching) {
                    TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search contacts", color = OppoColors.SecondaryText) },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = OppoColors.CardBg,
                            unfocusedContainerColor = OppoColors.CardBg,
                            focusedTextColor = OppoColors.White,
                            unfocusedTextColor = OppoColors.White,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(24.dp),
                        trailingIcon = {
                            IconButton(onClick = {
                                searchQuery = ""
                                isSearching = false
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "Close", tint = OppoColors.White)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = { isSearching = true }) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search contacts",
                            tint = OppoColors.White,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                }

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
                            text = { Text("Refresh", color = OppoColors.White) },
                            onClick = {
                                showMenu = false
                                onRefresh()
                            }
                        )
                    }
                }
            }

            if (!isSearching) {
                Text(
                    text = "Contacts",
                    color = OppoColors.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp, bottom = 12.dp)
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 22.dp),
                contentPadding = PaddingValues(bottom = 92.dp)
            ) {
                if (!isSearching) {
                    item(key = "my_profile") {
                        QuickContactRow(
                            title = "My profile",
                            circleColor = OppoColors.ProfileGreen,
                            icon = Icons.Filled.Person,
                            onClick = onRefresh
                        )
                    }
                    item(key = "my_groups") {
                        QuickContactRow(
                            title = "My groups",
                            circleColor = OppoColors.GroupsTeal,
                            icon = Icons.Filled.Groups,
                            onClick = onRefresh
                        )
                    }
                }

                if (favorites.isNotEmpty()) {
                    item(key = "header_fav") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, top = 12.dp, bottom = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Favorites",
                                tint = OppoColors.StarYellow,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    items(favorites, key = { "fav_${it.id}" }) { contact ->
                        ContactListRow(contact = contact, onClick = { onSelectContact(contact) })
                    }
                }

                grouped.forEach { (section, list) ->
                    item(key = "header_$section") {
                        Text(
                            text = section,
                            color = OppoColors.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp)
                        )
                    }
                    items(list, key = { "c_${section}_${it.id}" }) { contact ->
                        ContactListRow(contact = contact, onClick = { onSelectContact(contact) })
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 96.dp, bottom = 68.dp, end = 4.dp)
                .width(20.dp)
                .pointerInput(sectionPositions) {
                    detectVerticalDragGestures(
                        onDragEnd = { activeIndexChar = null },
                        onDragCancel = { activeIndexChar = null },
                        onVerticalDrag = { change, _ ->
                            val frac = (change.position.y / size.height.coerceAtLeast(1))
                                .coerceIn(0f, 0.999f)
                            val letter = indexRail[(frac * indexRail.size).toInt()]
                            activeIndexChar = letter
                            sectionPositions[letter]?.let { pos ->
                                scope.launch { listState.scrollToItem(pos) }
                            }
                        }
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            indexRail.forEach { ch ->
                Text(
                    text = ch,
                    color = if (activeIndexChar == ch) OppoColors.White else OppoColors.SecondaryText,
                    fontSize = 9.5.sp,
                    fontWeight = if (activeIndexChar == ch) FontWeight.Bold else FontWeight.Medium,
                    lineHeight = 11.sp,
                    modifier = Modifier.clickable {
                        sectionPositions[ch]?.let { pos ->
                            scope.launch { listState.scrollToItem(pos) }
                        }
                    }
                )
            }
        }

        activeIndexChar?.let { ch ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(OppoColors.FabSlateBlue.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = ch,
                    color = OppoColors.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        FloatingActionButton(
            onClick = onAddContact,
            shape = CircleShape,
            containerColor = OppoColors.FabSlateBlue,
            contentColor = OppoColors.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp)
                .size(56.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "New contact",
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun QuickContactRow(
    title: String,
    circleColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(circleColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = OppoColors.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            color = OppoColors.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ContactListRow(
    contact: ContactItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ContactAvatar(
            photoModel = contact.effectivePhotoModel,
            displayName = contact.displayName,
            size = 40.dp
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = contact.displayName,
            color = OppoColors.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
