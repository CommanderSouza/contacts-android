// SPDX-License-Identifier: GPL-3.0-or-later
package org.fossify.contacts

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.fossify.commons.extensions.contactsDB
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.contacts.Email
import org.fossify.commons.models.contacts.LocalContact
import org.fossify.contacts.activities.MainActivity
import org.fossify.contacts.activities.SettingsActivity
import org.fossify.contacts.extensions.config
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The main screen with made-up private contacts, drawn on the JVM in light and dark and with
 * Escale's square and round corners. `gradle :app:recordRoborazziDebug` redraws src/test/screenshots.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h800dp-xhdpi")
class ScreensTest(private val dark: Boolean, private val corner: Int) {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val name = (if (dark) "dark" else "light") + "_r$corner"

    @Before
    fun setUp() {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS, Manifest.permission.GET_ACCOUNTS)
        SampleLook.use(context, corner)
        val people = listOf("Ana Lima", "Bruno Costa", "Carla Souza", "Daniel Rocha", "Elisa Martins", "Felipe Alves", "Gabriela Dias", "Hugo Pereira")
        // Room refuses the main thread.
        kotlin.concurrent.thread {
            // The database outlives a test.
            context.contactsDB.getContacts().forEach { context.contactsDB.deleteContactId(it.id!!) }
            people.forEachIndexed { i, n ->
            val (first, last) = n.split(" ")
            val number = "+55 35 99${i}12-34${i}5"
            val id = context.contactsDB.insertOrUpdate(
                LocalContact(
                    null, "", first, "", last, "", "", null, "",
                    arrayListOf(PhoneNumber(number, Phone.TYPE_MOBILE, "", number.filter(Char::isDigit))),
                    arrayListOf(Email("${first.lowercase()}@example.com", 1, "")), arrayListOf(), if (i % 3 == 0) 1 else 0,
                    arrayListOf(), "", arrayListOf(), "", "", arrayListOf(), arrayListOf(), null,
                ),
            )
            if (i == 0) ana = id.toInt()
        } }.join()
    }

    /** The first made-up contact, for the contact screens. */
    private var ana = 0

    private fun settle() = repeat(40) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)); Thread.sleep(60) }

    private fun shoot(file: String, activity: Activity) {
        settle()
        // Lists filled after the first layout need one more pass.
        activity.window.decorView.requestLayout()
        settle()
        // The lists fade their rows in; a picture taken at once would show none.
        fun still(v: android.view.View) {
            v.clearAnimation()
            if (v is android.view.ViewGroup) {
                v.layoutAnimation = null
                for (i in 0 until v.childCount) still(v.getChildAt(i))
            }
        }
        still(activity.window.decorView)
        activity.window.decorView.captureRoboImage("src/test/screenshots/${file}_$name.png")
    }

    @Test
    fun contacts() = shoot("contacts", Robolectric.buildActivity(MainActivity::class.java).setup().get())

    private fun contact(activity: Class<out Activity>) = Robolectric.buildActivity(
        activity,
        android.content.Intent(context, activity).putExtra(org.fossify.commons.helpers.CONTACT_ID, ana).putExtra(org.fossify.commons.helpers.IS_PRIVATE, true),
    ).setup().get()

    @Test
    fun view() = shoot("view", contact(org.fossify.contacts.activities.ViewContactActivity::class.java))

    /** The person of [SampleMessengers], known by this many messengers. */
    private fun messengers(count: Int): Activity {
        SampleMessengers.use(count)
        val view = org.fossify.contacts.activities.ViewContactActivity::class.java
        val intent = android.content.Intent(context, view).putExtra(org.fossify.commons.helpers.CONTACT_ID, SampleMessengers.PERSON)
        return Robolectric.buildActivity(view, intent).setup().get().also { settle() }
    }

    private fun Activity.names(holder: Int) =
        findViewById<android.view.ViewGroup>(holder).children.filter { it.isVisible }.map { it.contentDescription.toString() }.toList()

    /** Two messengers fit beside the buttons for mail, calls and texts, and are not in the list of sources. */
    @Test
    fun messengers() {
        val activity = messengers(2)
        assertEquals(listOf("Signal", "WhatsApp"), activity.names(R.id.contact_call_actions_holder).take(2))
        assertEquals(1, activity.findViewById<android.view.ViewGroup>(R.id.contact_sources_holder).childCount)
        shoot("messengers", activity)
    }

    /** More take a row of their own. */
    @Test
    fun allMessengers() {
        val activity = messengers(5)
        assertEquals(listOf("Signal", "Telegram", "Threema", "Viber", "WhatsApp"), activity.names(R.id.contact_messengers_holder))
        assertEquals(3, activity.names(R.id.contact_call_actions_holder).size)
        shoot("messengers_all", activity)
    }

    /** A messenger's button asks for a message or a call. */
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun messengerActions() {
        val activity = messengers(2)
        activity.findViewById<android.view.ViewGroup>(R.id.contact_call_actions_holder).children.first { it.contentDescription == "WhatsApp" }.performClick()
        settle()
        captureScreenRoboImage("src/test/screenshots/messenger_actions_$name.png")
    }

    @Test
    fun edit() = shoot("edit", contact(org.fossify.contacts.activities.EditContactActivity::class.java))

    /** The groups tab; the tab last used opens first, and groups is the third. */
    private fun groupsTab(): Activity {
        context.config.defaultTab = org.fossify.commons.helpers.TAB_LAST_USED
        context.config.lastUsedViewPagerPage = 2
        return Robolectric.buildActivity(MainActivity::class.java).setup().get()
    }

    /** There are no groups: the empty state. */
    @Test
    fun groups() = shoot("groups", groupsTab())

    /** The empty state's button opens the dialog for a new group. */
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun newGroup() {
        val activity = groupsTab()
        settle()
        activity.findViewById<android.view.View>(R.id.groups_fragment).findViewById<android.view.View>(R.id.fragment_placeholder_2).performClick()
        settle()
        captureScreenRoboImage("src/test/screenshots/new_group_$name.png")
    }

    @Test
    fun settings() = shoot("settings", Robolectric.buildActivity(SettingsActivity::class.java).setup().get())

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0} corner={1}")
        fun cases() = listOf(arrayOf<Any>(false, 0), arrayOf<Any>(false, 24), arrayOf<Any>(true, 0), arrayOf<Any>(true, 24))
    }
}
