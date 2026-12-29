package com.example.contacts

import android.content.Context
import android.provider.ContactsContract
import com.example.util.TextNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Represents a single normalized phone entry loaded from the user's device contacts.
 */
data class ContactPhoneEntry(
    val id: String,
    val displayName: String,
    val phoneNumber: String,
    val searchableDigits: String,
    val typeLabelAr: String,
    val normalizedName: String
)

object ContactsHelper {

    private val BIDI_CONTROL_CHARS = Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")
    private val EXTRA_SPACES = Regex("\\s+")

    private val AR_DIGITS_MAP = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9'
    )

    /**
     * Cleans a raw phone number copied from ContactsContract or pasted by the user:
     * - converts Arabic/Persian digits to Latin digits
     * - strips invisible Unicode bidi marks
     * - keeps leading '+' (for international codes) and removes stray punctuation/extra spaces
     * - preserves exact digit sequence without truncating or corrupting any number
     */
    fun cleanPhoneNumber(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val converted = buildString(raw.length) {
            for (ch in raw) {
                append(AR_DIGITS_MAP[ch] ?: ch)
            }
        }
        val stripped = BIDI_CONTROL_CHARS.replace(converted, "").trim()
        val hasLeadingPlus = stripped.startsWith("+")
        val kept = buildString(stripped.length) {
            for (ch in stripped) {
                when {
                    ch in '0'..'9' -> append(ch)
                    ch == ' ' || ch == '-' -> append(' ')
                    ch == '(' || ch == ')' -> Unit
                    else -> Unit
                }
            }
        }
        val compact = EXTRA_SPACES.replace(kept, " ").trim()
        return if (hasLeadingPlus && compact.isNotEmpty()) "+$compact" else compact
    }

    /**
     * Extracts pure digits (with optional leading '+') for exact deduplication and fast search.
     */
    fun digitsKey(raw: String?): String {
        val cleaned = cleanPhoneNumber(raw)
        if (cleaned.isEmpty()) return ""
        val hasPlus = cleaned.startsWith("+")
        val digits = cleaned.filter { it in '0'..'9' }
        return if (digits.isEmpty()) "" else if (hasPlus) "+$digits" else digits
    }

    /**
     * Loads all contacts with phone numbers on Dispatchers.IO, deduplicating exact duplicates
     * (same contact name + exact digits) while keeping distinct numbers under the same contact.
     */
    suspend fun loadAllPhoneContacts(context: Context): List<ContactPhoneEntry> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<ContactPhoneEntry>()
            val seenKeys = HashSet<String>()

            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone._ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE,
                ContactsContract.CommonDataKinds.Phone.LABEL
            )

            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            ) ?: return@withContext emptyList()

            cursor.use { c ->
                val idIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val normNumIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)
                val typeIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

                while (c.moveToNext()) {
                    val rawNumber = if (numIdx >= 0) c.getString(numIdx).orEmpty() else ""
                    val rawNormNumber = if (normNumIdx >= 0) c.getString(normNumIdx).orEmpty() else ""
                    val cleanedDisplay = cleanPhoneNumber(rawNumber.ifBlank { rawNormNumber })
                    val exactDigits = digitsKey(rawNormNumber.ifBlank { rawNumber })
                    if (cleanedDisplay.isEmpty() || exactDigits.isEmpty()) continue

                    val rawName = if (nameIdx >= 0) c.getString(nameIdx).orEmpty().trim() else ""
                    val displayName = rawName.ifBlank { cleanedDisplay }
                    val normName = TextNormalizer.normalize(displayName)

                    // Avoid duplicate rows synced from multiple accounts (WhatsApp / Google / SIM)
                    val dedupeKey = "$normName|${exactDigits.filter { it in '0'..'9' }}"
                    if (!seenKeys.add(dedupeKey)) continue

                    val typeCode = if (typeIdx >= 0 && !c.isNull(typeIdx)) c.getInt(typeIdx) else ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    val customLabel = if (labelIdx >= 0 && !c.isNull(labelIdx)) c.getString(labelIdx).orEmpty().trim() else ""
                    val idStr = if (idIdx >= 0) c.getString(idIdx).orEmpty() else "${result.size}"

                    result += ContactPhoneEntry(
                        id = "${idStr}_$dedupeKey",
                        displayName = displayName,
                        phoneNumber = digitsKey(rawNumber.ifBlank { rawNormNumber }).ifBlank { cleanedDisplay },
                        searchableDigits = exactDigits.filter { it in '0'..'9' },
                        typeLabelAr = labelForPhoneType(typeCode, customLabel),
                        normalizedName = normName
                    )
                }
            }

            result.sortedWith(
                compareBy<ContactPhoneEntry> { it.normalizedName }
                    .thenBy { it.phoneNumber }
            )
        }

    fun filterContacts(contacts: List<ContactPhoneEntry>, query: String): List<ContactPhoneEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return contacts
        val normQuery = TextNormalizer.normalize(trimmed)
        val digitQuery = digitsKey(trimmed).filter { it in '0'..'9' }
        return contacts.filter { entry ->
            (normQuery.isNotEmpty() && entry.normalizedName.contains(normQuery)) ||
                (digitQuery.isNotEmpty() && entry.searchableDigits.contains(digitQuery))
        }
    }

    private fun labelForPhoneType(type: Int, customLabel: String): String = when (type) {
        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "جوال"
        ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "منزل"
        ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "عمل"
        ContactsContract.CommonDataKinds.Phone.TYPE_WORK_MOBILE -> "جوال العمل"
        ContactsContract.CommonDataKinds.Phone.TYPE_MAIN -> "رئيسي"
        ContactsContract.CommonDataKinds.Phone.TYPE_COMPANY_MAIN -> "الشركة"
        ContactsContract.CommonDataKinds.Phone.TYPE_CUSTOM -> customLabel.ifBlank { "مخصص" }
        else -> "أخرى"
    }
}
