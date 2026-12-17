package space.altavox.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.altavox.domain.finance.PhoneDialHelper

/**
 * Sanitized phone number (and optional display name) returned from the system phone book picker.
 */
data class PickedContactPhone(
    val phone: String,
    val displayName: String = ""
)

/**
 * Zero-permission system Contacts phone picker helper.
 *
 * Uses [Intent.ACTION_PICK] scoped to [ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE] so
 * Android grants temporary read access strictly to the single picked phone row without requesting
 * the broad READ_CONTACTS permission.
 */
object ContactPickerHelper {
    private const val MAX_DISPLAY_NAME_LENGTH = 120
    private val multiWhitespaceRegex = Regex("\\s+")

    fun createPickPhoneIntent(): Intent = Intent(Intent.ACTION_PICK).apply {
        type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
    }

    fun isTrustedContactsUri(uri: Uri): Boolean {
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.scheme, ignoreCase = true)) return false
        val authority = uri.authority?.trim().orEmpty()
        return authority == ContactsContract.AUTHORITY ||
            authority.endsWith("@${ContactsContract.AUTHORITY}")
    }

    fun sanitizePickedContact(rawPhone: String?, rawName: String?): PickedContactPhone? {
        val cleanedPhone = PhoneDialHelper.sanitizeForDialer(rawPhone.orEmpty())
        if (cleanedPhone.isEmpty()) return null
        val cleanedName = rawName.orEmpty()
            .map { if (it.isWhitespace()) ' ' else it }
            .filterNot { it.isISOControl() }
            .joinToString("")
            .replace(multiWhitespaceRegex, " ")
            .trim()
            .take(MAX_DISPLAY_NAME_LENGTH)
        return PickedContactPhone(phone = cleanedPhone, displayName = cleanedName)
    }

    fun readPickedContact(contentResolver: ContentResolver, uri: Uri): PickedContactPhone? {
        if (!isTrustedContactsUri(uri)) return null
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
        )
        return runCatching {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val rawPhone = if (numberIndex >= 0) cursor.getString(numberIndex) else null
                val rawName = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                sanitizePickedContact(rawPhone, rawName)
            }
        }.getOrNull()
    }
}

/**
 * Remembers a launcher that opens the device phone book to select a single phone number
 * without requesting READ_CONTACTS.
 */
@Composable
fun rememberContactPhonePicker(
    isSwahili: Boolean,
    onContactPicked: (PickedContactPhone) -> Unit,
    onUnavailable: ((String) -> Unit)? = null
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnPicked by rememberUpdatedState(onContactPicked)
    val latestOnUnavailable by rememberUpdatedState(onUnavailable)
    val latestIsSw by rememberUpdatedState(isSwahili)

    fun reportUnavailable(message: String) {
        val handler = latestOnUnavailable
        if (handler != null) {
            handler(message)
        } else {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                ContactPickerHelper.readPickedContact(context.contentResolver, uri)
            }
            if (picked != null) {
                latestOnPicked(picked)
            } else {
                reportUnavailable(
                    if (latestIsSw) {
                        "Imeshindwa kusoma namba ya simu iliyochaguliwa. Tafadhali andika namba mwenyewe."
                    } else {
                        "Could not read the selected phone number. Please type it manually."
                    }
                )
            }
        }
    }

    return remember(launcher) {
        {
            try {
                launcher.launch(ContactPickerHelper.createPickPhoneIntent())
            } catch (_: ActivityNotFoundException) {
                reportUnavailable(
                    if (latestIsSw) {
                        "Hakuna programu ya kitabu cha simu kwenye kifaa hiki."
                    } else {
                        "No contacts app is available on this device."
                    }
                )
            } catch (_: SecurityException) {
                reportUnavailable(
                    if (latestIsSw) {
                        "Haiwezekani kufungua kitabu cha simu. Tafadhali andika namba mwenyewe."
                    } else {
                        "Unable to open contacts. Please enter the phone number manually."
                    }
                )
            }
        }
    }
}

/**
 * Reusable 48dp trailing icon button that opens the system phone book to fill a phone input field.
 */
@Composable
fun ContactPhonePickerIconButton(
    isSwahili: Boolean,
    onContactPicked: (PickedContactPhone) -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    onUnavailable: ((String) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val launchPicker = rememberContactPhonePicker(
        isSwahili = isSwahili,
        onContactPicked = onContactPicked,
        onUnavailable = onUnavailable
    )
    IconButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            launchPicker()
        },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Icon(
            imageVector = Icons.Filled.Contacts,
            contentDescription = if (isSwahili) {
                "Chagua namba kutoka kitabu cha simu"
            } else {
                "Pick number from phone book"
            },
            modifier = Modifier.size(20.dp)
        )
    }
}
