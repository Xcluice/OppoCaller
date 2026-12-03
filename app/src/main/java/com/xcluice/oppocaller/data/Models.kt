package com.xcluice.oppocaller.data

enum class CallDirection {
    INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED
}

data class PhoneNumberEntry(
    val number: String,
    val normalizedNumber: String,
    val label: String = "Mobile",
    val region: String = "India",
    val isRecent: Boolean = false
)

data class ContactItem(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val phoneNumbers: List<PhoneNumberEntry>,
    val systemPhotoUri: String? = null,
    val customPhotoPath: String? = null,
    val isStarred: Boolean = false,
    val saveLocations: List<String> = listOf("This device"),
    val hasWhatsApp: Boolean = false,
    val hasTelegram: Boolean = false
) {
    val primaryNumber: String
        get() = phoneNumbers.firstOrNull()?.number.orEmpty()

    val effectivePhotoModel: Any?
        get() = customPhotoPath?.let { java.io.File(it).takeIf { f -> f.exists() } }
            ?: systemPhotoUri
}

data class CallLogItem(
    val id: Long,
    val contactId: Long?,
    val name: String?,
    val number: String,
    val direction: CallDirection,
    val dateMillis: Long,
    val durationSec: Long,
    val location: String?,
    val isVoLte: Boolean = true,
    val isHd: Boolean = true,
    val photoModel: Any? = null
)

data class UpdateInfo(
    val latestVersion: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val releasePageUrl: String
)
