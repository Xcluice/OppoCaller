package com.xcluice.oppocaller

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.xcluice.oppocaller.data.*
import com.xcluice.oppocaller.ui.components.ForceUpdateDialog
import com.xcluice.oppocaller.ui.components.OppoBottomBar
import com.xcluice.oppocaller.ui.screens.CallsScreen
import com.xcluice.oppocaller.ui.screens.ContactDetailScreen
import com.xcluice.oppocaller.ui.screens.ContactsScreen
import com.xcluice.oppocaller.ui.screens.SettingsScreen
import com.xcluice.oppocaller.ui.theme.OppoCallerTheme
import com.xcluice.oppocaller.ui.theme.OppoColors
import kotlinx.coroutines.launch

sealed interface AppScreen {
    data object Home : AppScreen
    data class ContactDetail(val contact: ContactItem) : AppScreen
    data object Settings : AppScreen
}

class MainActivity : ComponentActivity() {

    private var initialDialState = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#212121"))
        )
        handleDialIntent(intent)

        val prefs = AppPrefs(this)

        setContent {
            OppoCallerTheme {
                val scope = rememberCoroutineScope()
                var selectedTab by remember { mutableIntStateOf(0) }
                var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Home) }
                var contacts by remember { mutableStateOf<List<ContactItem>>(emptyList()) }
                var callLogs by remember { mutableStateOf<List<CallLogItem>>(emptyList()) }
                var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }

                fun reloadAll() {
                    scope.launch {
                        val loadedContacts = PhoneRepository.loadContacts(this@MainActivity)
                        contacts = loadedContacts
                        callLogs = PhoneRepository.loadCallLogs(this@MainActivity, loadedContacts)
                        val screen = currentScreen
                        if (screen is AppScreen.ContactDetail) {
                            val updated = loadedContacts.firstOrNull { it.id == screen.contact.id }
                            if (updated != null) {
                                currentScreen = AppScreen.ContactDetail(updated)
                            }
                        }
                    }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    reloadAll()
                }

                val defaultDialerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    reloadAll()
                }

                fun requestDefaultDialer() {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val rm = getSystemService(RoleManager::class.java)
                        if (rm != null && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
                            defaultDialerLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                        } else {
                            Toast.makeText(this@MainActivity, "Already set as default Phone app", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                            putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
                        }
                        runCatching { defaultDialerLauncher.launch(intent) }
                    }
                }

                LaunchedEffect(Unit) {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_CONTACTS,
                            Manifest.permission.WRITE_CONTACTS,
                            Manifest.permission.READ_CALL_LOG,
                            Manifest.permission.WRITE_CALL_LOG,
                            Manifest.permission.CALL_PHONE,
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.ANSWER_PHONE_CALLS
                        )
                    )
                    updateInfo = UpdateChecker.checkForUpdate()
                }

                BackHandler(enabled = currentScreen !is AppScreen.Home) {
                    currentScreen = AppScreen.Home
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OppoColors.Black)
                ) {
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            if (targetState is AppScreen.Home) {
                                (slideInHorizontally(tween(220)) { -it / 4 } + fadeIn(tween(220))) togetherWith
                                    (slideOutHorizontally(tween(220)) { it } + fadeOut(tween(180)))
                            } else {
                                (slideInHorizontally(tween(240)) { it } + fadeIn(tween(220))) togetherWith
                                    (slideOutHorizontally(tween(220)) { -it / 4 } + fadeOut(tween(180)))
                            }
                        },
                        label = "coloros_nav"
                    ) { screen ->
                        when (screen) {
                            is AppScreen.Home -> {
                                Scaffold(
                                    containerColor = OppoColors.Black,
                                    bottomBar = {
                                        OppoBottomBar(
                                            selectedTab = selectedTab,
                                            onSelectTab = { selectedTab = it }
                                        )
                                    }
                                ) { innerPadding ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(bottom = innerPadding.calculateBottomPadding())
                                    ) {
                                        if (selectedTab == 0) {
                                            CallsScreen(
                                                callLogs = callLogs,
                                                contacts = contacts,
                                                prefs = prefs,
                                                initialDialNumber = initialDialState.value,
                                                onInitialDialConsumed = { initialDialState.value = "" },
                                                onPlaceCall = { PhoneRepository.placeCall(this@MainActivity, it) },
                                                onOpenContactDetail = { log ->
                                                    val matched = contacts.firstOrNull { c ->
                                                        c.id == log.contactId || c.phoneNumbers.any {
                                                            it.normalizedNumber == ContactPhotoStore.normalizeDigits(log.number)
                                                        }
                                                    } ?: ContactItem(
                                                        id = -1L,
                                                        lookupKey = "",
                                                        displayName = log.name ?: log.number,
                                                        phoneNumbers = listOf(
                                                            PhoneNumberEntry(
                                                                number = log.number,
                                                                normalizedNumber = ContactPhotoStore.normalizeDigits(log.number),
                                                                region = log.location ?: "India"
                                                            )
                                                        ),
                                                        customPhotoPath = ContactPhotoStore.getCustomPhotoFile(
                                                            this@MainActivity, null, log.number
                                                        )?.absolutePath
                                                    )
                                                    currentScreen = AppScreen.ContactDetail(matched)
                                                },
                                                onOpenSettings = { currentScreen = AppScreen.Settings },
                                                onDeleteCallLog = { id ->
                                                    PhoneRepository.deleteCallLog(this@MainActivity, id)
                                                    reloadAll()
                                                },
                                                onAddContactWithNumber = { PhoneRepository.openAddContact(this@MainActivity, it) },
                                                onRequestDefaultDialer = { requestDefaultDialer() }
                                            )
                                        } else {
                                            ContactsScreen(
                                                contacts = contacts,
                                                onSelectContact = { currentScreen = AppScreen.ContactDetail(it) },
                                                onAddContact = { PhoneRepository.openAddContact(this@MainActivity) },
                                                onOpenSettings = { currentScreen = AppScreen.Settings },
                                                onRefresh = { reloadAll() }
                                            )
                                        }
                                    }
                                }
                            }

                            is AppScreen.ContactDetail -> {
                                val c = screen.contact
                                val digitsSet = c.phoneNumbers.map { it.normalizedNumber }.toSet()
                                val relatedLogs = callLogs.filter { log ->
                                    (c.id > 0L && log.contactId == c.id) ||
                                        ContactPhotoStore.normalizeDigits(log.number) in digitsSet
                                }
                                ContactDetailScreen(
                                    contact = c,
                                    contactCallLogs = relatedLogs,
                                    onBack = { currentScreen = AppScreen.Home },
                                    onToggleStar = { starred ->
                                        if (c.id > 0L) {
                                            PhoneRepository.toggleStarred(this@MainActivity, c.id, starred)
                                            reloadAll()
                                        }
                                    },
                                    onEditContact = {
                                        if (c.id > 0L) PhoneRepository.openEditContact(this@MainActivity, c.id, c.lookupKey)
                                    },
                                    onSetContactPhoto = { uri ->
                                        val saved = ContactPhotoStore.saveContactPhoto(
                                            context = this@MainActivity,
                                            contactId = c.id,
                                            numbers = c.phoneNumbers.map { it.number },
                                            sourceUri = uri
                                        )
                                        if (saved != null) {
                                            currentScreen = AppScreen.ContactDetail(
                                                c.copy(customPhotoPath = saved.absolutePath)
                                            )
                                            reloadAll()
                                            Toast.makeText(this@MainActivity, "Contact picture updated", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onRemoveContactPhoto = {
                                        ContactPhotoStore.removeContactPhoto(
                                            this@MainActivity,
                                            c.id,
                                            c.phoneNumbers.map { it.number }
                                        )
                                        currentScreen = AppScreen.ContactDetail(c.copy(customPhotoPath = null))
                                        reloadAll()
                                    },
                                    onPlaceCall = { PhoneRepository.placeCall(this@MainActivity, it) },
                                    onSendSms = { PhoneRepository.openSms(this@MainActivity, it) },
                                    onVideoCall = { PhoneRepository.openVideoCall(this@MainActivity, it) },
                                    onOpenWhatsApp = { PhoneRepository.openWhatsApp(this@MainActivity, it) },
                                    onOpenTelegram = { PhoneRepository.openTelegram(this@MainActivity, it) },
                                    onBlockNumber = { num ->
                                        prefs.addBlockedNumber(num)
                                        Toast.makeText(this@MainActivity, "Blocked $num", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }

                            is AppScreen.Settings -> {
                                SettingsScreen(
                                    prefs = prefs,
                                    onBack = { currentScreen = AppScreen.Home },
                                    onOpenSimSettings = { PhoneRepository.openSimSettings(this@MainActivity) },
                                    onRequestDefaultDialer = { requestDefaultDialer() },
                                    onCheckForUpdate = {
                                        scope.launch {
                                            val info = UpdateChecker.checkForUpdate()
                                            if (info != null) {
                                                updateInfo = info
                                            } else {
                                                Toast.makeText(this@MainActivity, "You're on the latest version", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }

                    updateInfo?.let { info ->
                        ForceUpdateDialog(
                            updateInfo = info,
                            onUpdateClick = {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkDownloadUrl)))
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDialIntent(intent)
    }

    private fun handleDialIntent(intent: Intent?) {
        val data = intent?.data
        if (data?.scheme == "tel") {
            initialDialState.value = data.schemeSpecificPart.orEmpty()
        }
    }
}
