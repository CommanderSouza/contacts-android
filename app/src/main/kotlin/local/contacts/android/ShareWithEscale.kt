package local.contacts.android

import android.content.Context
import android.os.Bundle
import local.escale.integration.EscaleProvider
import org.fossify.commons.extensions.normalizePhoneNumber
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.helpers.LocalContactsHelper
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.extensions.config

/**
 * What Escale's search can ask here: `search`, with the words in arg and a `limit`, finds the private contacts, which
 * only this app has. The others are in Android's own list, where Escale finds them by itself. With sharing turned off
 * in the settings, nothing is ever found.
 */
class ShareWithEscale : EscaleProvider() {
    override fun answer(context: Context, method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "search") return null
        val words = arg.orEmpty().normalizeString().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val found = if (words.isEmpty() || !context.config.showPrivateContacts) emptyList() else
            LocalContactsHelper(context).getAllContacts()
                .filter { contact -> contact.isAbout(words) }
                .sortedWith(compareByDescending<Contact> { it.getNameToDisplay().normalizeString().startsWith(words.first(), true) }.thenBy { it.getNameToDisplay() })
                .take(extras?.getInt("limit", 5) ?: 5)
        return Bundle().apply {
            putBoolean("ready", true)
            putIntArray("ids", found.map { it.id }.toIntArray())
            putStringArray("names", found.map { it.getNameToDisplay() }.toTypedArray())
            putStringArray("numbers", found.map { it.phoneNumbers.firstOrNull()?.value.orEmpty() }.toTypedArray())
        }
    }

    /** All [words] in the name, or the only one in a phone number. */
    private fun Contact.isAbout(words: List<String>): Boolean {
        val name = "${getNameToDisplay()} $nickname ${organization.company}".normalizeString()
        if (words.all { name.contains(it, true) }) return true
        val digits = words.joinToString("").normalizePhoneNumber()
        return digits.length > 2 && words.all { word -> word.none { it.isLetter() } } &&
            phoneNumbers.any { it.value.normalizePhoneNumber().contains(digits) }
    }
}
