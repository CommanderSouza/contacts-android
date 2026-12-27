package org.fossify.contacts.activities

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.isVisible
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.FitCenter
import com.bumptech.glide.load.resource.bitmap.RoundedCorners
import com.bumptech.glide.request.RequestOptions
import org.fossify.commons.dialogs.CallConfirmationDialog
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.SelectAlarmSoundDialog
import org.fossify.commons.escale.EscaleCards
import org.fossify.commons.extensions.*
import org.fossify.commons.helpers.*
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.contacts.*
import org.fossify.contacts.R
import org.fossify.contacts.databinding.*
import org.fossify.contacts.dialogs.ChooseSocialDialog
import org.fossify.contacts.dialogs.ManageVisibleFieldsDialog
import org.fossify.contacts.extensions.*
import org.fossify.contacts.helpers.*
import java.util.Locale
import kotlin.math.max

class ViewContactActivity : ContactActivity() {
    private var isViewIntent = false
    private var wasEditLaunched = false
    private var duplicateContacts = ArrayList<Contact>()
    private var contactSources = ArrayList<ContactSource>()
    private var showFields = 0
    private var fullContact: Contact? = null    // contact with all fields filled from duplicates
    private var duplicateInitialized = false
    private var ringtoneRow: ItemDetailBinding? = null
    private val mergeDuplicate: Boolean get() = config.mergeDuplicateContacts
    private val binding by viewBinding(ActivityViewContactBinding::inflate)

    companion object {
        private const val COMPARABLE_PHONE_NUMBER_LENGTH = 9
        private const val MESSENGER_TAG = "messenger"
        private const val MIN_ACTIONS_IN_ROW = 4
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        setupEdgeToEdge(padBottomSystem = listOf(binding.contactScrollview))

        showFields = config.showContactFields
        setupMenu()
        setupMaterialScrollListener(binding.contactScrollview, binding.contactAppbar)
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.contactAppbar, NavigationIcon.Arrow)
        isViewIntent = intent.action == ContactsContract.QuickContact.ACTION_QUICK_CONTACT || intent.action == Intent.ACTION_VIEW
        if (isViewIntent) {
            handlePermission(PERMISSION_READ_CONTACTS) {
                if (it) {
                    ensureBackgroundThread {
                        initContact()
                    }
                } else {
                    toast(org.fossify.commons.R.string.no_contacts_permission)
                    finish()
                }
            }
        } else {
            ensureBackgroundThread {
                initContact()
            }
        }
    }

    override fun onBackPressedCompat(): Boolean {
        return if (binding.contactPhotoBig.alpha == 1f) {
            hideBigContactPhoto()
            true
        } else {
            false
        }
    }

    private fun setupMenu() {
        binding.contactToolbar.menu.apply {
            findItem(R.id.share).setOnMenuItemClickListener {
                if (fullContact != null) {
                    shareContact(fullContact!!)
                }
                true
            }

            findItem(R.id.edit).setOnMenuItemClickListener {
                if (contact != null) {
                    launchEditContact(contact!!, false)
                }
                true
            }

            findItem(R.id.open_with).setOnMenuItemClickListener {
                openWith()
                true
            }

            findItem(R.id.delete).setOnMenuItemClickListener {
                deleteContactWithMergeLogic()
                true
            }

            findItem(R.id.manage_visible_fields).setOnMenuItemClickListener {
                ManageVisibleFieldsDialog(this@ViewContactActivity) {
                    showFields = config.showContactFields
                    ensureBackgroundThread {
                        initContact()
                    }
                }
                true
            }
        }
    }

    private fun initContact() {
        var wasLookupKeyUsed = false
        var contactId: Int
        try {
            contactId = intent.getIntExtra(CONTACT_ID, 0)
        } catch (e: Exception) {
            return
        }

        if (contactId == 0 && isViewIntent) {
            val data = intent.data
            if (data != null) {
                val rawId = if (data.path!!.contains("lookup")) {
                    val lookupKey = getLookupKeyFromUri(data)
                    if (lookupKey != null) {
                        contact = ContactsHelper(this).getContactWithLookupKey(lookupKey)
                        fullContact = contact
                        wasLookupKeyUsed = true
                    }

                    getLookupUriRawId(data)
                } else {
                    getContactUriRawId(data)
                }

                if (rawId != -1) {
                    contactId = rawId
                }
            }
        }

        if (contactId != 0 && !wasLookupKeyUsed) {
            contact = ContactsHelper(this).getContactWithId(contactId, intent.getBooleanExtra(IS_PRIVATE, false))
            fullContact = contact

            if (contact == null) {
                if (!wasEditLaunched) {
                    toast(org.fossify.commons.R.string.unknown_error_occurred)
                }
                finish()
            } else {
                runOnUiThread {
                    gotContact()
                }
            }
        } else {
            if (contact == null) {
                finish()
            } else {
                runOnUiThread {
                    gotContact()
                }
            }
        }
    }

    private fun gotContact() {
        if (isDestroyed || isFinishing) {
            return
        }

        binding.contactScrollview.beVisible()
        setupViewContact()
        binding.contactSendSms.beVisibleIf(contact!!.phoneNumbers.isNotEmpty())
        binding.contactStartCall.beVisibleIf(contact!!.phoneNumbers.isNotEmpty())
        binding.contactSendEmail.beVisibleIf(contact!!.emails.isNotEmpty())

        if (contact!!.photoUri.isEmpty() && contact!!.photo == null) {
            showPhotoPlaceholder(binding.contactPhoto)
        } else {
            updateContactPhoto(contact!!.photoUri, binding.contactPhoto, contact!!.photo)
            val options = RequestOptions()
                .transform(FitCenter(), RoundedCorners(resources.getDimension(org.fossify.commons.R.dimen.normal_margin).toInt()))

            Glide.with(this)
                .load(contact!!.photo ?: currentContactPhotoPath)
                .apply(options)
                .into(binding.contactPhotoBig)

            binding.contactPhoto.setOnClickListener {
                binding.contactPhotoBig.alpha = 0f
                binding.contactPhotoBig.beVisible()
                binding.contactPhotoBig.animate().alpha(1f).start()
            }

            binding.contactPhotoBig.setOnClickListener {
                hideBigContactPhoto()
            }
        }

        binding.contactSendSms.setOnClickListener { trySendSMS() }
        binding.contactStartCall.setOnClickListener { tryInitiateCall(contact!!) { startCallIntent(it) } }
        binding.contactSendEmail.setOnClickListener { trySendEmail() }

        binding.contactSendSms.setOnLongClickListener { toast(org.fossify.commons.R.string.send_sms); true; }
        binding.contactStartCall.setOnLongClickListener { toast(org.fossify.commons.R.string.call_contact); true; }
        binding.contactSendEmail.setOnLongClickListener { toast(org.fossify.commons.R.string.send_email); true; }

        binding.contactToolbar.menu.findItem(R.id.open_with).isVisible = contact?.isPrivate() == false
    }

    private fun setupViewContact() {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        setupFavorite()
        setupNames()

        ContactsHelper(this).getContactSources {
            contactSources = it
            runOnUiThread {
                setupContactDetails()
            }
        }

        initializeDuplicateContacts {
            duplicateInitialized = true
            setupContactDetails()
        }
    }

    private fun setupContactDetails() {
        if (isFinishing || isDestroyed || contact == null) {
            return
        }

        setupPhoneNumbers()
        setupEmails()
        setupAddresses()
        setupIMs()
        setupEvents()
        setupWebsites()
        setupGroups()
        setupMessengers()
        setupContactSources()
        setupNotes()
        setupRingtone()
        setupOrganization()
    }

    private fun launchEditContact(contact: Contact, editExactContact: Boolean) {
        wasEditLaunched = true
        duplicateInitialized = false
        if (editExactContact) {
            editContact(contact)
        } else {
            editContact(contact, config.mergeDuplicateContacts)
        }
    }

    private fun openWith() {
        if (contact != null) {
            val uri = getContactPublicUri(contact!!)
            launchViewContactIntent(uri)
        }
    }

    private fun setupFavorite() {
        binding.contactToggleFavorite.apply {
            tag = contact!!.starred
            setImageDrawable(getStarDrawable(tag == 1))

            setOnClickListener {
                val newIsStarred = if (tag == 1) 0 else 1
                ensureBackgroundThread {
                    val contacts = arrayListOf(contact!!)
                    if (newIsStarred == 1) {
                        ContactsHelper(context).addFavorites(contacts)
                    } else {
                        ContactsHelper(context).removeFavorites(contacts)
                    }
                }
                contact!!.starred = newIsStarred
                tag = contact!!.starred
                setImageDrawable(getStarDrawable(tag == 1))
            }

            setOnLongClickListener { toast(R.string.toggle_favorite); true; }
        }
    }

    private fun setupNames() {
        var displayName = contact!!.getNameToDisplay()
        if (contact!!.nickname.isNotEmpty()) {
            displayName += " (${contact!!.nickname})"
        }

        val showNameFields = showFields and SHOW_PREFIX_FIELD != 0 || showFields and SHOW_FIRST_NAME_FIELD != 0 || showFields and SHOW_MIDDLE_NAME_FIELD != 0 ||
            showFields and SHOW_SURNAME_FIELD != 0 || showFields and SHOW_SUFFIX_FIELD != 0

        binding.contactName.text = displayName
        binding.contactName.copyOnLongClick(displayName)
        binding.contactName.beVisibleIf(displayName.isNotEmpty() && (contact!!.isABusinessContact() || showNameFields))
    }

    /** Adds a row that says [value] and under it what that is; the group's first one shows its [icon]. */
    private fun LinearLayout.addDetail(icon: Int, value: String, kind: String, onClick: (() -> Unit)? = null): ItemDetailBinding {
        val isFirst = childCount == 0
        return ItemDetailBinding.inflate(layoutInflater, this, false).apply {
            addView(root)
            if (isFirst) detailIcon.setImageResource(icon) else detailIcon.beInvisible()
            detailValue.text = value
            detailKind.text = kind
            detailKind.beVisibleIf(kind.isNotEmpty())
            root.copyOnLongClick(value)
            if (onClick != null) root.setOnClickListener { onClick() }
        }
    }

    /** Fills the group with one row for each of [items], or hides it when there are none. */
    private fun <T> LinearLayout.showDetails(field: Int, items: Iterable<T>, add: LinearLayout.(T) -> Unit) {
        removeAllViews()
        if (showFields and field != 0) items.forEach { add(it) }
        beVisibleIf(childCount > 0)
        EscaleCards.group(this)
    }

    private fun setupPhoneNumbers() {
        var phoneNumbers = contact!!.phoneNumbers.toMutableSet() as LinkedHashSet<PhoneNumber>

        if (mergeDuplicate) {
            duplicateContacts.forEach {
                phoneNumbers.addAll(it.phoneNumbers)
            }
        }

        if (duplicateInitialized) {
            val contactDefaultsNumbers = contact!!.phoneNumbers.filter { it.isPrimary }
            val duplicateContactsDefaultNumbers = duplicateContacts.flatMap { it.phoneNumbers }.filter { it.isPrimary }
            val defaultNumbers = (contactDefaultsNumbers + duplicateContactsDefaultNumbers).toSet()

            if (defaultNumbers.size > 1 && defaultNumbers.distinctBy { it.normalizedNumber }.size > 1) {
                phoneNumbers.forEach { it.isPrimary = false }
            } else if (defaultNumbers.size == 1) {
                if (mergeDuplicate) {
                    val defaultNumber = defaultNumbers.first()
                    val candidate = phoneNumbers.find { it.normalizedNumber == defaultNumber.normalizedNumber && !it.isPrimary }
                    candidate?.isPrimary = true
                } else {
                    duplicateContactsDefaultNumbers.forEach { defaultNumber ->
                        val candidate = phoneNumbers.find { it.normalizedNumber == defaultNumber.normalizedNumber && !it.isPrimary }
                        candidate?.isPrimary = true
                    }
                }
            }
        }

        phoneNumbers = phoneNumbers.distinctBy {
            if (it.normalizedNumber.length >= COMPARABLE_PHONE_NUMBER_LENGTH) {
                it.normalizedNumber.substring(it.normalizedNumber.length - COMPARABLE_PHONE_NUMBER_LENGTH)
            } else {
                it.normalizedNumber
            }
        }.toMutableSet() as LinkedHashSet<PhoneNumber>

        phoneNumbers = phoneNumbers.sortedBy { it.type }.toMutableSet() as LinkedHashSet<PhoneNumber>
        fullContact!!.phoneNumbers = phoneNumbers.toMutableList() as ArrayList<PhoneNumber>
        binding.contactNumbersHolder.showDetails(SHOW_PHONE_NUMBERS_FIELD, phoneNumbers) { phoneNumber ->
            val number = if (config.formatPhoneNumbers) phoneNumber.value.formatPhoneNumber() else phoneNumber.value
            val type = getPhoneNumberTypeText(phoneNumber.type, phoneNumber.label)
            val row = addDetail(org.fossify.commons.R.drawable.ic_phone_vector, number, type) {
                if (config.showCallConfirmation) {
                    CallConfirmationDialog(this@ViewContactActivity, phoneNumber.value) {
                        startCallIntent(phoneNumber.value)
                    }
                } else {
                    startCallIntent(phoneNumber.value)
                }
            }
            row.root.copyOnLongClick(phoneNumber.value)
            row.detailDefault.beVisibleIf(phoneNumber.isPrimary)
        }

        // make sure the Call and SMS buttons are visible if any phone number is shown
        if (phoneNumbers.isNotEmpty()) {
            binding.contactSendSms.beVisible()
            binding.contactStartCall.beVisible()
        }
    }

    // a contact cannot have different emails per contact source. Such contacts are handled as separate ones, not duplicates of each other
    private fun setupEmails() {
        binding.contactEmailsHolder.showDetails(SHOW_EMAILS_FIELD, contact!!.emails) { email ->
            addDetail(org.fossify.commons.R.drawable.ic_mail_vector, email.value, getEmailTypeText(email.type, email.label)) {
                sendEmailIntent(email.value)
            }
        }
    }

    private fun setupAddresses() {
        var addresses = contact!!.addresses.toMutableSet() as LinkedHashSet<Address>

        if (mergeDuplicate) {
            duplicateContacts.forEach {
                addresses.addAll(it.addresses)
            }
        }

        addresses = addresses.sortedBy { it.type }.toMutableSet() as LinkedHashSet<Address>
        fullContact!!.addresses = addresses.toMutableList() as ArrayList<Address>
        binding.contactAddressesHolder.showDetails(SHOW_ADDRESSES_FIELD, addresses) { address ->
            addDetail(org.fossify.commons.R.drawable.ic_place_vector, address.value, getAddressTypeText(address.type, address.label)) {
                sendAddressIntent(address.value)
            }
        }
    }

    private fun setupIMs() {
        var IMs = contact!!.IMs.toMutableSet() as LinkedHashSet<IM>

        if (mergeDuplicate) {
            duplicateContacts.forEach {
                IMs.addAll(it.IMs)
            }
        }

        IMs = IMs.sortedBy { it.type }.toMutableSet() as LinkedHashSet<IM>
        fullContact!!.IMs = IMs.toMutableList() as ArrayList<IM>
        binding.contactImsHolder.showDetails(SHOW_IMS_FIELD, IMs) { IM ->
            addDetail(org.fossify.commons.R.drawable.ic_sms_vector, IM.value, getIMTypeText(IM.type, IM.label))
        }
    }

    private fun setupEvents() {
        var events = contact!!.events.toMutableSet() as LinkedHashSet<Event>

        if (mergeDuplicate) {
            duplicateContacts.forEach {
                events.addAll(it.events)
            }
        }

        events = events.sortedBy { it.type }.toMutableSet() as LinkedHashSet<Event>
        fullContact!!.events = events.toMutableList() as ArrayList<Event>
        binding.contactEventsHolder.showDetails(SHOW_EVENTS_FIELD, events) { event ->
            val row = addDetail(R.drawable.ic_cake_vector, event.value, getString(getEventTextId(event.type)))
            event.value.getDateTimeFromDateString(true, row.detailValue)
        }
    }

    private fun setupWebsites() {
        var websites = contact!!.websites.toMutableSet() as LinkedHashSet<String>

        if (mergeDuplicate) {
            duplicateContacts.forEach {
                websites.addAll(it.websites)
            }
        }

        websites = websites.sorted().toMutableSet() as LinkedHashSet<String>
        fullContact!!.websites = websites.toMutableList() as ArrayList<String>
        binding.contactWebsitesHolder.showDetails(SHOW_WEBSITES_FIELD, websites) { url ->
            addDetail(org.fossify.commons.R.drawable.ic_link_vector, url, getString(org.fossify.commons.R.string.website)) {
                openWebsiteIntent(url)
            }
        }
    }

    private fun setupGroups() {
        var groups = contact!!.groups.toMutableSet() as LinkedHashSet<Group>

        if (mergeDuplicate) {
            duplicateContacts.forEach {
                groups.addAll(it.groups)
            }
        }

        groups = groups.sortedBy { it.title }.toMutableSet() as LinkedHashSet<Group>
        fullContact!!.groups = groups.toMutableList() as ArrayList<Group>
        binding.contactGroupsHolder.showDetails(SHOW_GROUPS_FIELD, groups) { group ->
            addDetail(org.fossify.commons.R.drawable.ic_people_vector, group.title, "")
        }
    }

    /** The contact and, when merging, its duplicates, each with the name of the source it is kept in. */
    private fun getNamedSources(): List<Pair<Contact, String>> {
        val contacts = if (mergeDuplicate) listOf(contact!!) + duplicateContacts else listOf(contact!!)
        return contacts
            .map { it to getPublicContactSourceSync(it.source, contactSources) }
            .sortedBy { (_, source) -> source.lowercase(Locale.getDefault()) }
    }

    /**
     * The messengers which know this contact, as buttons beside those for calling and texting, or in
     * a row under them when they don't all fit.
     */
    private fun setupMessengers() {
        val row = binding.contactCallActionsHolder
        val rowBelow = binding.contactMessengersHolder
        arrayOf(row, rowBelow).forEach { holder ->
            holder.children.filter { it.tag == MESSENGER_TAG }.toList().forEach(holder::removeView)
        }

        val messengers = getNamedSources()
            .filter { (_, source) -> getMessengerPackage(source) != null }
            .groupBy { (_, source) -> source.lowercase() }
        val holder = if (row.children.count { it.isVisible } + messengers.size <= getActionsInRow()) row else rowBelow
        messengers.values.forEach { entries ->
            val name = entries.first().second
            ItemMessengerBinding.inflate(layoutInflater, holder, false).root.apply {
                tag = MESSENGER_TAG
                contentDescription = name
                setImageDrawable(getPackageDrawable(getMessengerPackage(name)!!))
                setOnClickListener { showSocialActions(entries.map { (contact, _) -> contact.id }) }
                setOnLongClickListener { toast(name); true; }
                // The star stays the last one.
                holder.addView(this, if (holder === row) row.indexOfChild(binding.contactToggleFavorite) else -1)
            }
        }
        rowBelow.beVisibleIf(rowBelow.childCount > 0)
        // Few buttons keep to the middle instead of stretching over the whole width.
        arrayOf(row, rowBelow).forEach { it.weightSum = max(MIN_ACTIONS_IN_ROW, it.children.count { it.isVisible }).toFloat() }
    }

    /** How many action buttons of at least 48 dp fit next to each other. */
    private fun getActionsInRow(): Int {
        val size = resources.getDimensionPixelSize(R.dimen.contact_actions_size)
        val gap = resources.getDimensionPixelSize(org.fossify.commons.R.dimen.medium_margin)
        val margin = resources.getDimensionPixelSize(org.fossify.commons.R.dimen.normal_margin)
        return (resources.displayMetrics.widthPixels - 2 * margin + gap) / (size + gap)
    }

    private fun setupContactSources() {
        val sources = getNamedSources().filter { (_, source) -> getMessengerPackage(source) == null }
        binding.contactSourcesHolder.showDetails(SHOW_CONTACT_SOURCE_FIELD, sources) { (contact, source) ->
            val name = source.ifEmpty { getString(R.string.phone_storage) }
            val row = addDetail(R.drawable.ic_account_box_vector, name, getString(R.string.contact_source)) {
                launchEditContact(contact, true)
            }
            row.root.copyOnLongClick(source)
        }
    }

    private fun setupNotes() {
        binding.contactNotesHolder.showDetails(SHOW_NOTES_FIELD, listOf(contact!!.notes).filter { it.isNotEmpty() }) { notes ->
            addDetail(org.fossify.commons.R.drawable.ic_label_vector, notes, getString(org.fossify.commons.R.string.notes))
        }
    }

    private fun setupRingtone() {
        val ringtone = contact!!.ringtone?.takeIf { it != getDefaultRingtoneUri().toString() }
        ringtoneRow = null
        binding.contactRingtoneHolder.showDetails(SHOW_RINGTONE_FIELD, listOfNotNull(ringtone)) {
            val noSound = getString(org.fossify.commons.R.string.no_sound)
            ringtoneRow = addDetail(org.fossify.commons.R.drawable.ic_bell_vector, noSound, getString(R.string.ringtone), ::pickRingtone)
        }

        if (ringtoneRow != null && ringtone!!.isNotEmpty() && ringtone != SILENT) {
            systemRingtoneSelected(Uri.parse(ringtone))
        }
    }

    private fun showRingtone(title: String?) {
        ringtoneRow?.apply {
            detailValue.text = title
            root.copyOnLongClick(title.orEmpty())
        }
    }

    private fun pickRingtone() {
        try {
            startActivityForResult(getRingtonePickerIntent(), INTENT_SELECT_RINGTONE)
        } catch (e: Exception) {
            val currentRingtone = contact!!.ringtone ?: getDefaultAlarmSound(RingtoneManager.TYPE_RINGTONE).uri
            SelectAlarmSoundDialog(
                this@ViewContactActivity,
                currentRingtone,
                AudioManager.STREAM_RING,
                PICK_RINGTONE_INTENT_ID,
                RingtoneManager.TYPE_RINGTONE,
                true,
                onAlarmPicked = {
                    showRingtone(it?.title)
                    ringtoneUpdated(it?.uri)
                },
                onAlarmSoundDeleted = {}
            )
        }
    }

    private fun setupOrganization() {
        val organization = contact!!.organization
        val lines = listOf(
            organization.company to getString(R.string.company),
            organization.jobPosition to getString(R.string.job_position)
        )
        binding.contactOrganizationHolder.showDetails(SHOW_ORGANIZATION_FIELD, lines.filter { (value, _) -> value.isNotEmpty() }) { (value, kind) ->
            addDetail(org.fossify.commons.R.drawable.ic_business_vector, value, kind)
        }
    }

    private fun showSocialActions(contactIds: List<Int>) {
        ensureBackgroundThread {
            val actions = contactIds.flatMapTo(ArrayList()) { getSocialActions(it) }
            runOnUiThread {
                if (!isDestroyed && !isFinishing) {
                    ChooseSocialDialog(this@ViewContactActivity, actions) { action ->
                        Intent(Intent.ACTION_VIEW).apply {
                            val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, action.dataId)
                            setDataAndType(uri, action.mimetype)
                            flags = Intent.FLAG_ACTIVITY_CLEAR_TASK
                            try {
                                startActivity(this)
                            } catch (e: SecurityException) {
                                handlePermission(PERMISSION_CALL_PHONE) { success ->
                                    if (success) {
                                        startActivity(this)
                                    } else {
                                        toast(org.fossify.commons.R.string.no_phone_call_permission)
                                    }
                                }
                            } catch (e: ActivityNotFoundException) {
                                toast(org.fossify.commons.R.string.no_app_found)
                            } catch (e: Exception) {
                                showErrorToast(e)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun customRingtoneSelected(ringtonePath: String) {
        showRingtone(ringtonePath.getFilenameFromPath())
        ringtoneUpdated(ringtonePath)
    }

    override fun systemRingtoneSelected(uri: Uri?) {
        val contactRingtone = RingtoneManager.getRingtone(this, uri)
        showRingtone(contactRingtone.getTitle(this))
        ringtoneUpdated(uri?.toString() ?: "")
    }

    private fun ringtoneUpdated(path: String?) {
        contact!!.ringtone = path

        ensureBackgroundThread {
            if (contact!!.isPrivate()) {
                LocalContactsHelper(this).updateRingtone(contact!!.contactId, path ?: "")
            } else {
                ContactsHelper(this).updateRingtone(contact!!.contactId.toString(), path ?: "")
            }
        }
    }

    private fun initializeDuplicateContacts(callback: () -> Unit) {
        getDuplicateContacts(contact!!, false) {
            duplicateContacts = it
            runOnUiThread {
                callback()
            }
        }
    }

    private fun deleteContactWithMergeLogic() {
        val addition = if (mergeDuplicate && duplicateContacts.isNotEmpty()) {
            "\n\n${getString(R.string.delete_from_all_sources)}"
        } else {
            ""
        }

        val message = "${getString(org.fossify.commons.R.string.proceed_with_deletion)}$addition"
        ConfirmationDialog(this, message) {
            if (contact != null) {
                ContactsHelper(this).deleteContact(contact!!, mergeDuplicate) {
                    finish()
                }
            }
        }
    }

    private fun getStarDrawable(on: Boolean) =
        resources.getDrawable(if (on) org.fossify.commons.R.drawable.ic_star_vector else org.fossify.commons.R.drawable.ic_star_outline_vector)

    private fun hideBigContactPhoto() {
        binding.contactPhotoBig.animate().alpha(0f).withEndAction { binding.contactPhotoBig.beGone() }.start()
    }

    private fun View.copyOnLongClick(value: String) {
        setOnLongClickListener {
            copyToClipboard(value)
            true
        }
    }
}
