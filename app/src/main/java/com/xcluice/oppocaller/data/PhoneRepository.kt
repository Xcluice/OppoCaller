package com.xcluice.oppocaller.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PhoneRepository {

    fun hasReadContacts(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun hasReadCallLog(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    suspend fun loadContacts(context: Context): List<ContactItem> = withContext(Dispatchers.IO) {
        if (!hasReadContacts(context)) return@withContext emptyList()

        val contactMap = LinkedHashMap<Long, MutableContactBuilder>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idxId = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val idxLookup = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
            val idxName = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val idxNum = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val idxType = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
            val idxLabel = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)
            val idxPhoto = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
            val idxStarred = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idxId)
                val lookup = cursor.getString(idxLookup).orEmpty()
                val name = cursor.getString(idxName).orEmpty().ifBlank { "Unknown" }
                val number = cursor.getString(idxNum).orEmpty().trim()
                val type = cursor.getInt(idxType)
                val customLabel = cursor.getString(idxLabel)
                val photoUri = cursor.getString(idxPhoto)
                val starred = cursor.getInt(idxStarred) == 1

                val label = ContactsContract.CommonDataKinds.Phone
                    .getTypeLabel(context.resources, type, customLabel).toString()

                val builder = contactMap.getOrPut(id) {
                    MutableContactBuilder(
                        id = id,
                        lookupKey = lookup,
                        displayName = name,
                        systemPhotoUri = photoUri,
                        isStarred = starred
                    )
                }
                if (number.isNotBlank()) {
                    val norm = ContactPhotoStore.normalizeDigits(number)
                    if (builder.numbers.none { it.number == number }) {
                        builder.numbers.add(
                            PhoneNumberEntry(
                                number = number,
                                normalizedNumber = norm,
                                label = label,
                                region = inferRegion(number),
                                isRecent = false
                            )
                        )
                    }
                }
            }
        }

        try {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts.CONTACT_ID,
                    ContactsContract.RawContacts.ACCOUNT_TYPE
                ),
                null,
                null,
                null
            )?.use { c ->
                val idxCid = c.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                val idxAcc = c.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                while (c.moveToNext()) {
                    val cid = c.getLong(idxCid)
                    val acc = c.getString(idxAcc).orEmpty().lowercase()
                    val builder = contactMap[cid] ?: continue
                    when {
                        acc.contains("whatsapp") -> {
                            builder.hasWhatsApp = true
                            builder.locations.add("WhatsApp")
                        }
                        acc.contains("telegram") -> {
                            builder.hasTelegram = true
                            builder.locations.add("Telegram")
                        }
                        acc.contains("google") -> builder.locations.add("Google")
                        else -> builder.locations.add("This device")
                    }
                }
            }
        } catch (_: Exception) { }

        contactMap.values.map { b ->
            val customFile = ContactPhotoStore.getCustomPhotoFile(
                context,
                b.id,
                b.numbers.firstOrNull()?.number
            )
            ContactItem(
                id = b.id,
                lookupKey = b.lookupKey,
                displayName = b.displayName,
                phoneNumbers = b.numbers,
                systemPhotoUri = b.systemPhotoUri,
                customPhotoPath = customFile?.absolutePath,
                isStarred = b.isStarred,
                saveLocations = b.locations.ifEmpty { linkedSetOf("This device") }.toList(),
                hasWhatsApp = b.hasWhatsApp,
                hasTelegram = b.hasTelegram
            )
        }
    }

    suspend fun loadCallLogs(
        context: Context,
        contacts: List<ContactItem>
    ): List<CallLogItem> = withContext(Dispatchers.IO) {
        if (!hasReadCallLog(context)) return@withContext emptyList()

        val contactByDigits = HashMap<String, ContactItem>()
        contacts.forEach { c ->
            c.phoneNumbers.forEach { pn ->
                if (pn.normalizedNumber.length >= 7) {
                    contactByDigits[pn.normalizedNumber] = c
                }
            }
        }

        val items = ArrayList<CallLogItem>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.GEOCODED_LOCATION,
            CallLog.Calls.FEATURES
        )

        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            val idxId = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
            val idxName = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
            val idxNum = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
            val idxType = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
            val idxDate = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
            val idxDur = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
            val idxGeo = cursor.getColumnIndexOrThrow(CallLog.Calls.GEOCODED_LOCATION)
            val idxFeat = cursor.getColumnIndexOrThrow(CallLog.Calls.FEATURES)

            var count = 0
            while (cursor.moveToNext() && count < 300) {
                count++
                val id = cursor.getLong(idxId)
                val cachedName = cursor.getString(idxName)
                val number = cursor.getString(idxNum).orEmpty()
                val rawType = cursor.getInt(idxType)
                val date = cursor.getLong(idxDate)
                val dur = cursor.getLong(idxDur)
                val geo = cursor.getString(idxGeo)
                val features = cursor.getInt(idxFeat)

                val matched = contactByDigits[ContactPhotoStore.normalizeDigits(number)]
                val direction = when (rawType) {
                    CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                    CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                    CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
                    CallLog.Calls.BLOCKED_TYPE -> CallDirection.BLOCKED
                    CallLog.Calls.REJECTED_TYPE -> CallDirection.REJECTED
                    else -> CallDirection.INCOMING
                }

                val isHd = (features and CallLog.Calls.FEATURES_HD_CALL) != 0 ||
                    (direction != CallDirection.BLOCKED && dur > 0)

                val customPhoto = ContactPhotoStore.getCustomPhotoFile(context, matched?.id, number)

                items.add(
                    CallLogItem(
                        id = id,
                        contactId = matched?.id,
                        name = matched?.displayName ?: cachedName?.takeIf { it.isNotBlank() },
                        number = number,
                        direction = direction,
                        dateMillis = date,
                        durationSec = dur,
                        location = geo?.takeIf { it.isNotBlank() } ?: inferRegion(number),
                        isVoLte = true,
                        isHd = isHd,
                        photoModel = customPhoto ?: matched?.systemPhotoUri
                    )
                )
            }
        }
        items
    }

    fun toggleStarred(context: Context, contactId: Long, starred: Boolean): Boolean {
        return try {
            val values = ContentValues().apply {
                put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
            }
            val updated = context.contentResolver.update(
                ContactsContract.Contacts.CONTENT_URI,
                values,
                "${ContactsContract.Contacts._ID} = ?",
                arrayOf(contactId.toString())
            )
            updated > 0
        } catch (_: Exception) {
            false
        }
    }

    fun deleteCallLog(context: Context, callLogId: Long): Boolean {
        return try {
            context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID} = ?",
                arrayOf(callLogId.toString())
            ) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun placeCall(context: Context, number: String) {
        val clean = number.trim()
        if (clean.isBlank()) return
        val uri = Uri.parse("tel:${Uri.encode(clean)}")
        val hasCallPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCallPerm) {
            try {
                val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                if (tm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    tm.placeCall(uri, android.os.Bundle())
                    return
                }
            } catch (_: Exception) { }
            val intent = Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            val intent = Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openSms(context: Context, number: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openVideoCall(context: Context, number: String) {
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}")).apply {
            putExtra("android.telecom.extra.START_CALL_WITH_VIDEO_STATE", 3)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure { placeCall(context, number) }
    }

    fun openWhatsApp(context: Context, number: String) {
        val digits = number.filter { it.isDigit() }
        val uri = Uri.parse("https://wa.me/$digits")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openTelegram(context: Context, number: String) {
        val clean = number.filter { it.isDigit() || it == '+' }
        val uri = Uri.parse("https://t.me/$clean")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openAddContact(context: Context, number: String? = null) {
        val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            if (!number.isNullOrBlank()) {
                putExtra(ContactsContract.Intents.Insert.PHONE, number)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openEditContact(context: Context, contactId: Long, lookupKey: String) {
        val uri = ContactsContract.Contacts.getLookupUri(contactId, lookupKey)
        val intent = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(uri, ContactsContract.Contacts.CONTENT_ITEM_TYPE)
            putExtra("finishActivityOnSaveCompleted", true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openSimSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private fun inferRegion(number: String): String {
        val trimmed = number.trim()
        return when {
            trimmed.startsWith("+91") || (trimmed.filter { it.isDigit() }.length == 10) -> "India"
            trimmed.startsWith("+1") -> "United States"
            trimmed.startsWith("+44") -> "United Kingdom"
            trimmed.startsWith("+971") -> "UAE"
            else -> "Mobile"
        }
    }

    private class MutableContactBuilder(
        val id: Long,
        val lookupKey: String,
        val displayName: String,
        val systemPhotoUri: String?,
        val isStarred: Boolean,
        val numbers: MutableList<PhoneNumberEntry> = mutableListOf(),
        val locations: LinkedHashSet<String> = linkedSetOf(),
        var hasWhatsApp: Boolean = false,
        var hasTelegram: Boolean = false
    )
}
