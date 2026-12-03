package com.xcluice.oppocaller.data

import android.content.ContentProviderOperation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object ContactPhotoStore {

    private fun photosDir(context: Context): File {
        val dir = File(context.filesDir, "contact_photos")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun normalizeDigits(number: String): String {
        val digits = number.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    fun getCustomPhotoFile(context: Context, contactId: Long?, number: String? = null): File? {
        val dir = photosDir(context)
        if (contactId != null && contactId > 0L) {
            val byId = File(dir, "contact_$contactId.jpg")
            if (byId.exists()) return byId
        }
        if (!number.isNullOrBlank()) {
            val key = normalizeDigits(number)
            if (key.length >= 7) {
                val byNum = File(dir, "phone_$key.jpg")
                if (byNum.exists()) return byNum
            }
        }
        return null
    }

    fun saveContactPhoto(
        context: Context,
        contactId: Long,
        numbers: List<String>,
        sourceUri: Uri
    ): File? {
        return try {
            val rawBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: return null
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
            val scaled = scaleCenterBitmap(decoded, 1080)

            val outStream = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 90, outStream)
            val jpegBytes = outStream.toByteArray()

            val dir = photosDir(context)
            val mainFile = File(dir, "contact_$contactId.jpg")
            FileOutputStream(mainFile).use { it.write(jpegBytes) }

            numbers.forEach { num ->
                val key = normalizeDigits(num)
                if (key.length >= 7) {
                    FileOutputStream(File(dir, "phone_$key.jpg")).use { it.write(jpegBytes) }
                }
            }

            trySyncToSystemContacts(context, contactId, scaled)

            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            mainFile
        } catch (_: Exception) {
            null
        }
    }

    fun removeContactPhoto(context: Context, contactId: Long, numbers: List<String>) {
        val dir = photosDir(context)
        File(dir, "contact_$contactId.jpg").delete()
        numbers.forEach { num ->
            val key = normalizeDigits(num)
            if (key.length >= 7) File(dir, "phone_$key.jpg").delete()
        }
    }

    private fun scaleCenterBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(src, (w * ratio).toInt(), (h * ratio).toInt(), true)
    }

    private fun trySyncToSystemContacts(context: Context, contactId: Long, bitmap: Bitmap) {
        try {
            val thumb = scaleCenterBitmap(bitmap, 512)
            val baos = ByteArrayOutputStream()
            thumb.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val bytes = baos.toByteArray()
            if (thumb !== bitmap) thumb.recycle()

            val rawContactId = queryRawContactId(context, contactId) ?: return
            val ops = arrayListOf<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                        arrayOf(rawContactId.toString(), ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, bytes)
                    .build()
            )
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        } catch (_: Exception) {
        }
    }

    private fun queryRawContactId(context: Context, contactId: Long): Long? {
        context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null
        )?.use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return null
    }
}
