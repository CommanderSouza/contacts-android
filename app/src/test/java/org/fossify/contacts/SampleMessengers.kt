// SPDX-License-Identifier: GPL-3.0-or-later
package org.fossify.contacts

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import org.robolectric.Robolectric

/** A made-up person kept in a Google account and in messengers, in the place of Android's contacts. */
class SampleMessengers : ContentProvider() {
    /** One table with the columns the app asks of ContactsContract.Data, so that its own conditions work. */
    private val db = SQLiteDatabase.create(null).apply {
        execSQL("CREATE TABLE data (_id INTEGER PRIMARY KEY, contact_id INTEGER, raw_contact_id INTEGER, ${COLUMNS.joinToString()})")
    }

    private fun add(rawContact: Int, account: String, type: String, mimetype: String, vararg data: Pair<String, String>) {
        db.insertOrThrow("data", null, ContentValues().apply {
            put("raw_contact_id", rawContact); put("contact_id", 1); put("starred", 0)
            put("account_name", account); put("account_type", type); put("account_type_and_data_set", type); put("mimetype", mimetype)
            data.forEach { (column, value) -> put(column, value) }
        })
    }

    private fun fill(messengers: Int) {
        val name = arrayOf(StructuredName.GIVEN_NAME to "Julia", StructuredName.FAMILY_NAME to "Ramos")
        add(PERSON, "julia@example.com", "com.google", StructuredName.CONTENT_ITEM_TYPE, *name)
        add(PERSON, "julia@example.com", "com.google", Phone.CONTENT_ITEM_TYPE, Phone.NUMBER to NUMBER, Phone.TYPE to "2")
        add(PERSON, "julia@example.com", "com.google", "vnd.android.cursor.item/email_v2", "data1" to "julia@example.com", "data2" to "1")
        MESSENGERS.take(messengers).forEachIndexed { i, (account, type, mimetypes) ->
            add(PERSON + 1 + i, account, type, StructuredName.CONTENT_ITEM_TYPE, *name)
            mimetypes.forEachIndexed { n, mimetype -> add(PERSON + 1 + i, account, type, mimetype, "data3" to "${listOf("Message", "Voice call", "Video call")[n]} $NUMBER") }
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor {
        val kind = when (uri.path) {
            "/data", "/raw_contacts" -> null
            "/data/phones" -> Phone.CONTENT_ITEM_TYPE
            "/data/emails" -> "vnd.android.cursor.item/email_v2"
            else -> return MatrixCursor(projection)
        }
        val where = listOfNotNull(selection?.let { "($it)" }, kind?.let { "mimetype = '$it'" }).joinToString(" AND ")
        return db.query("data", projection, where, args, null, null, order)
    }

    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?) = 0

    companion object {
        const val PERSON = 1
        private const val NUMBER = "+55 35 99123-0001"
        private val COLUMNS = listOf(
            "mimetype", "account_name", "account_type", "account_type_and_data_set", "starred", "custom_ringtone",
            "photo_uri", "photo_thumb_uri", "is_primary", "lookup",
        ) + (1..15).map { "data$it" }

        /** The accounts are named as the messengers name theirs: Telegram and Viber by a number. */
        private val MESSENGERS = listOf(
            Triple("WhatsApp", "com.whatsapp", listOf("vnd.com.whatsapp.profile", "vnd.com.whatsapp.voip.call", "vnd.com.whatsapp.video.call")),
            Triple("Signal", "org.thoughtcrime.securesms", listOf("vnd.org.thoughtcrime.securesms.contact", "vnd.org.thoughtcrime.securesms.call")),
            Triple("5535991230009", "org.telegram.messenger", listOf("vnd.org.telegram.messenger.android.profile")),
            Triple("+5535991230009", "com.viber.voip", listOf("vnd.com.viber.voip.viber_number_message")),
            Triple("Threema", "ch.threema.app", listOf("vnd.ch.threema.app.profile")),
        ).map { (account, type, mimetypes) -> Triple(account, type, mimetypes.map { "vnd.android.cursor.item/$it" }) }

        fun use(messengers: Int) {
            val info = ProviderInfo().apply { authority = "com.android.contacts"; name = authority; exported = true }
            Robolectric.buildContentProvider(SampleMessengers::class.java).create(info).get().fill(messengers)
        }
    }
}
