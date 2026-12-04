package com.example.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/**
 * Looks up real saved contacts on the device for an incoming phone number.
 * Returns null if the number is blank/private/hidden, permission is missing, or no contact matches.
 */
object ContactLookupHelper {

    fun lookupContactName(context: Context, phoneNumber: String?): String? {
        val raw = phoneNumber?.trim().orEmpty()
        if (raw.isEmpty() || isHiddenOrUnknownNumber(raw)) return null

        val hasContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContacts) return null

        return runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(raw)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    fun isHiddenOrUnknownNumber(number: String?): Boolean {
        val lower = number?.trim()?.lowercase().orEmpty()
        return lower.isEmpty() ||
            lower == "unknown" ||
            lower == "private" ||
            lower == "restricted" ||
            lower == "anonymous" ||
            lower == "-1" ||
            lower == "-2" ||
            lower == "-3"
    }

    fun buildIncomingCallAnnouncement(callerDisplayName: String?): String {
        val clean = callerDisplayName?.trim().orEmpty()
        val callerSegment = if (clean.isNotEmpty() && !isHiddenOrUnknownNumber(clean)) {
            clean
        } else {
            "an unknown number"
        }
        return "Sir, you have a call from $callerSegment. Do you want to receive the call?"
    }
}
