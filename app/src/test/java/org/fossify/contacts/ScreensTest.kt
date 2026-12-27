// SPDX-License-Identifier: GPL-3.0-or-later
package org.fossify.contacts

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.view.View
import android.widget.EditText
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.bumptech.glide.Glide
import com.bumptech.glide.GlideBuilder
import com.bumptech.glide.request.RequestOptions
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.ByteArrayOutputStream
import org.fossify.commons.R as CommonsR
import org.fossify.commons.activities.AboutActivity
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.contactsDB
import org.fossify.commons.extensions.groupsDB
import org.fossify.commons.helpers.APP_NAME
import org.fossify.commons.helpers.APP_PACKAGE_NAME
import org.fossify.commons.helpers.APP_REPOSITORY_NAME
import org.fossify.commons.helpers.APP_VERSION_NAME
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.helpers.FIRST_GROUP_ID
import org.fossify.commons.helpers.TAB_LAST_USED
import org.fossify.commons.helpers.VIEW_TYPE_GRID
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.RadioItem
import org.fossify.commons.models.contacts.Address
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.Email
import org.fossify.commons.models.contacts.Event
import org.fossify.commons.models.contacts.Group
import org.fossify.commons.models.contacts.IM
import org.fossify.commons.models.contacts.LocalContact
import org.fossify.contacts.activities.GroupContactsActivity
import org.fossify.contacts.activities.InsertOrEditContactActivity
import org.fossify.contacts.activities.MainActivity
import org.fossify.contacts.activities.SettingsActivity
import org.fossify.contacts.activities.SimpleActivity
import org.fossify.contacts.adapters.ContactsAdapter
import org.fossify.contacts.dialogs.ChangeSortingDialog
import org.fossify.contacts.dialogs.ExportContactsDialog
import org.fossify.contacts.dialogs.FilterContactSourcesDialog
import org.fossify.contacts.dialogs.ManageVisibleFieldsDialog
import org.fossify.contacts.dialogs.SelectContactsDialog
import org.fossify.contacts.dialogs.SelectGroupsDialog
import org.fossify.contacts.extensions.config
import org.fossify.contacts.helpers.GROUP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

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
        // Bitmaps in graphics memory do not exist here.
        Glide.init(context, GlideBuilder().setDefaultRequestOptions(RequestOptions().disallowHardwareConfig()))
        val people = listOf("Ana Lima", "Bruno Costa", "Carla Souza", "Daniel Rocha", "Elisa Martins", "Felipe Alves", "Gabriela Dias", "Hugo Pereira")
        // Room refuses the main thread.
        kotlin.concurrent.thread {
            // The database outlives a test.
            context.groupsDB.getGroups().forEach { context.groupsDB.deleteGroupId(it.id!!) }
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

    /** The lists fade their rows in; a picture taken at once would show none. */
    private fun still(v: View) {
        v.clearAnimation()
        if (v is android.view.ViewGroup) {
            v.layoutAnimation = null
            for (i in 0 until v.childCount) still(v.getChildAt(i))
        }
    }

    private fun shoot(file: String, activity: Activity) {
        settle()
        // Lists filled after the first layout need one more pass.
        activity.window.decorView.requestLayout()
        settle()
        still(activity.window.decorView)
        activity.window.decorView.captureRoboImage("src/test/screenshots/${file}_$name.png")
    }

    @Test
    fun contacts() = shoot("contacts", Robolectric.buildActivity(MainActivity::class.java).setup().get())

    private fun contact(activity: Class<out Activity>) = Robolectric.buildActivity(
        activity,
        Intent(context, activity).putExtra(org.fossify.commons.helpers.CONTACT_ID, ana).putExtra(org.fossify.commons.helpers.IS_PRIVATE, true),
    ).setup().get()

    @Test
    fun view() = shoot("view", contact(org.fossify.contacts.activities.ViewContactActivity::class.java))

    /** The person of [SampleMessengers], known by this many messengers. */
    private fun messengers(count: Int): Activity {
        SampleMessengers.use(count)
        val view = org.fossify.contacts.activities.ViewContactActivity::class.java
        val intent = Intent(context, view).putExtra(org.fossify.commons.helpers.CONTACT_ID, SampleMessengers.PERSON)
        return Robolectric.buildActivity(view, intent).setup().get().also { settle() }
    }

    private fun Activity.names(holder: Int) =
        findViewById<android.view.ViewGroup>(holder).children.filter { it.isVisible }.map { it.contentDescription.toString() }.toList()

    /** Two messengers fit between the button for mail and the star, and are not in the list of sources. */
    @Test
    fun messengers() {
        val activity = messengers(2)
        assertEquals(listOf("Signal", "WhatsApp"), activity.names(R.id.contact_call_actions_holder).drop(3).dropLast(1))
        assertEquals(1, activity.findViewById<android.view.ViewGroup>(R.id.contact_sources_holder).childCount)
        shoot("messengers", activity)
    }

    /** More take a row of their own. */
    @Test
    fun allMessengers() {
        val activity = messengers(5)
        assertEquals(listOf("Signal", "Telegram", "Threema", "Viber", "WhatsApp"), activity.names(R.id.contact_messengers_holder))
        assertEquals(4, activity.names(R.id.contact_call_actions_holder).size)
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

    @Test
    fun about() {
        Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val intent = Intent(context, AboutActivity::class.java)
            .putExtra(APP_NAME, "Contacts").putExtra(APP_VERSION_NAME, "1.0").putExtra(APP_PACKAGE_NAME, context.packageName).putExtra(APP_REPOSITORY_NAME, "Contacts")
        shoot("about", Robolectric.buildActivity(AboutActivity::class.java, intent).setup().get())
    }

    /** The main screen opened on one of its tabs. */
    private fun main(tab: Int = 0): Activity {
        context.config.defaultTab = TAB_LAST_USED
        context.config.lastUsedViewPagerPage = tab
        return Robolectric.buildActivity(MainActivity::class.java).setup().get().also { settle() }
    }

    private fun Activity.list(fragment: Int) = findViewById<View>(fragment).findViewById<RecyclerView>(R.id.fragment_list)

    /** A dialog lies in a window of its own, which only a picture of the whole screen has. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shootScreen(file: String) {
        settle()
        ShadowDialog.getLatestDialog()?.window?.decorView?.let(::still)
        captureScreenRoboImage("src/test/screenshots/${file}_$name.png")
    }

    private fun database(work: () -> Unit) = kotlin.concurrent.thread { work() }.join()

    @Test
    fun favorites() = shoot("favorites", main(1))

    @Test
    fun favoritesGrid() {
        context.config.viewType = VIEW_TYPE_GRID
        context.config.contactsGridColumnCount = 3
        shoot("favorites_grid", main(1))
    }

    @Test
    fun search() {
        val activity = main()
        activity.findViewById<EditText>(CommonsR.id.top_toolbar_search).setText("da")
        shoot("search", activity)
    }

    @Test
    fun searchNothing() {
        val activity = main()
        activity.findViewById<EditText>(CommonsR.id.top_toolbar_search).setText("xyz")
        shoot("search_nothing", activity)
    }

    @Test
    fun selection() {
        val list = main().also { shoot("contacts", it) }.list(R.id.contacts_fragment)
        val row = { position: Int -> list.layoutManager!!.findViewByPosition(position)!! }
        row(1).performLongClick()
        settle()
        row(2).performClick()
        settle()
        assertEquals(listOf(false, true, true, false), (0..3).map { row(it).isSelected })
        shoot("selection", list.context as Activity)
    }

    /** A group's ends follow its rows when one leaves. */
    @Test
    fun cardsFollowTheirRows() {
        val list = main().also { shoot("contacts", it) }.list(R.id.contacts_fragment)
        val tops = { list.children.sortedBy { it.top }.map { list.layoutManager!!.getTopDecorationHeight(it) }.toList() }
        assertEquals(0, tops().first())
        assertTrue(tops().drop(1).all { it > 0 })
        (list.adapter as ContactsAdapter).apply { contactItems = contactItems.drop(1).toMutableList(); notifyItemRemoved(0) }
        settle()
        assertEquals(0, tops().first())
        assertTrue(tops().drop(1).all { it > 0 })
    }

    @Test
    fun nobody() {
        database { context.contactsDB.getContacts().forEach { context.contactsDB.deleteContactId(it.id!!) } }
        shoot("nobody", main())
    }

    @Test
    fun noFavorites() {
        database { context.contactsDB.getContacts().forEach { context.contactsDB.updateStarred(0, it.id!!) } }
        shoot("no_favorites", main(1))
    }

    private val family = Group(FIRST_GROUP_ID, "Family")

    private fun someGroups() = database {
        listOf(family, Group(FIRST_GROUP_ID + 1, "Climbing on Saturdays"), Group(FIRST_GROUP_ID + 2, "Work")).forEach { context.groupsDB.insertOrUpdate(it) }
        context.contactsDB.getContacts().take(3).forEach { it.groups = arrayListOf(FIRST_GROUP_ID); context.contactsDB.insertOrUpdate(it) }
    }

    @Test
    fun groupsList() {
        someGroups()
        shoot("groups_list", main(2))
    }

    private fun group(group: Group) =
        Robolectric.buildActivity(GroupContactsActivity::class.java, Intent(context, GroupContactsActivity::class.java).putExtra(GROUP, group)).setup().get()

    @Test
    fun groupContacts() {
        someGroups()
        shoot("group_contacts", group(family))
    }

    @Test
    fun groupNobody() = shoot("group_nobody", group(Group(FIRST_GROUP_ID + 2, "Work")))

    /** Everything a contact can have, on a screen high enough for it. */
    private fun everything(photo: Boolean = false, longName: Boolean = false) {
        RuntimeEnvironment.setQualifiers("+h2000dp")
        someGroups()
        if (!longName) context.config.showContactFields = -1
        database {
            context.contactsDB.insertOrUpdate(
                LocalContact(
                    ana, "Dr.", if (longName) "Maria Aparecida Fernanda" else "Ana", "Clara", if (longName) "Cavalcanti de Albuquerque" else "Lima", "", "Aninha",
                    if (photo) picture() else null, "",
                    arrayListOf(
                        PhoneNumber("+55 35 99012-3405", Phone.TYPE_MOBILE, "", "+5535990123405", true),
                        PhoneNumber("+55 35 3471-0000", Phone.TYPE_WORK, "", "+553534710000"),
                    ),
                    arrayListOf(Email("ana@example.com", 1, ""), Email("ana.clara.lima.silva@university.example.com", 2, "")),
                    arrayListOf(Event("1990-05-17", 3), Event("2018-09-01", 1)), 1,
                    arrayListOf(Address("12 Garden Street\nSanta Rita do Sapucaí", 1, "")), "Allergic to peanuts. Prefers a text over a call.",
                    arrayListOf(FIRST_GROUP_ID, FIRST_GROUP_ID + 1), "Example Labs", "Engineer", arrayListOf("https://example.com/ana"),
                    arrayListOf(IM("ana.lima", 7, "")), "",
                ),
            )
        }
    }

    /** A made-up photo: a sun over hills. */
    private fun picture(): ByteArray {
        val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            drawColor(0xFF9CC9E8.toInt())
            drawCircle(350f, 160f, 60f, paint.apply { color = 0xFFFFE08A.toInt() })
            drawCircle(120f, 560f, 280f, paint.apply { color = 0xFF5E8C61.toInt() })
            drawCircle(420f, 600f, 260f, paint.apply { color = 0xFF3F6B4A.toInt() })
        }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private val editor = org.fossify.contacts.activities.EditContactActivity::class.java
    private val viewer = org.fossify.contacts.activities.ViewContactActivity::class.java

    @Test
    fun viewEverything() {
        everything(photo = true)
        val activity = contact(viewer)
        // A photo starts to fade in when it is first drawn.
        repeat(2) { shoot("view_everything", activity) }
        activity.findViewById<View>(R.id.contact_photo).performClick()
        shoot("photo", activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.contact_ringtone_holder).visibility)
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun menu() {
        contact(viewer).also { settle() }.findViewById<androidx.appcompat.widget.Toolbar>(R.id.contact_toolbar).showOverflowMenu()
        shootScreen("menu")
    }

    @Test
    fun editEverything() {
        everything()
        shoot("edit_everything", contact(editor))
    }

    @Test
    fun newContact() = shoot("new_contact", Robolectric.buildActivity(editor).setup().get())

    /** Android's largest text and long words. */
    @Test
    fun largeText() {
        everything(longName = true)
        RuntimeEnvironment.setFontScale(2f)
        SampleLook.use(context, corner)
        shoot("large_view", contact(viewer))
        shoot("large_edit", contact(editor))
        RuntimeEnvironment.setQualifiers("+h800dp")
        shoot("large_contacts", main())
        shoot("large_settings", Robolectric.buildActivity(SettingsActivity::class.java).setup().get())
    }

    @Test
    fun insertOrEdit() = shoot("insert", Robolectric.buildActivity(InsertOrEditContactActivity::class.java, Intent(Intent.ACTION_INSERT_OR_EDIT)).setup().get())

    private fun dialog(file: String, show: (SimpleActivity) -> Unit) {
        val activity = main() as SimpleActivity
        show(activity)
        shootScreen("dialog_$file")
    }

    @Test
    fun dialogSort() = dialog("sort") { ChangeSortingDialog(it, true) {} }

    @Test
    fun dialogFilter() = dialog("filter") { FilterContactSourcesDialog(it) {} }

    @Test
    fun dialogFields() = dialog("fields") { ManageVisibleFieldsDialog(it) {} }

    @Test
    fun dialogConfirm() = dialog("confirm") { ConfirmationDialog(it, "Are you sure you want to delete \"Ana Lima\"?") {} }

    @Test
    fun dialogChoose() = dialog("choose") {
        RadioGroupDialog(it, arrayListOf(RadioItem(0, "Small"), RadioItem(1, "Medium"), RadioItem(2, "Large")), 1) {}
    }

    @Test
    fun dialogContacts() = dialog("contacts") { activity ->
        ContactsHelper(activity).getContacts { SelectContactsDialog(activity, it, true, false, it.take(2) as ArrayList<Contact>) { _, _ -> } }
    }

    @Test
    fun dialogGroups() {
        someGroups()
        dialog("groups") { SelectGroupsDialog(it, arrayListOf(family)) {} }
    }

    @Test
    fun dialogBackup() = dialog("export") { ExportContactsDialog(it, "", true) { _, _ -> } }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0} corner={1}")
        fun cases() = listOf(arrayOf<Any>(false, 0), arrayOf<Any>(false, 24), arrayOf<Any>(true, 0), arrayOf<Any>(true, 24))
    }
}
