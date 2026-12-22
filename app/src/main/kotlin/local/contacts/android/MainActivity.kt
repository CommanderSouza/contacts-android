package local.contacts.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import org.fossify.commons.helpers.CONTACT_ID
import org.fossify.commons.helpers.IS_PRIVATE
import org.fossify.contacts.activities.SplashActivity
import org.fossify.contacts.activities.ViewContactActivity

/** Where Escale opens the app, as in the others it works with: at the private contact in `id`, or at the start. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = if (intent.action == ACTION_OPEN) intent.getIntExtra("id", 0) else 0
        startActivity(
            if (id == 0) Intent(this, SplashActivity::class.java)
            else Intent(this, ViewContactActivity::class.java).putExtra(CONTACT_ID, id).putExtra(IS_PRIVATE, true)
        )
        finish()
    }

    private companion object {
        const val ACTION_OPEN = "local.contacts.action.OPEN"
    }
}
