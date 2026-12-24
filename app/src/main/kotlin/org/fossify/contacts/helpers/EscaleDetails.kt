// SPDX-License-Identifier: GPL-3.0-or-later
package org.fossify.contacts.helpers

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import org.fossify.contacts.R
import org.fossify.commons.R as CommonsR

/**
 * A contact's details as Escale's groups: the numbers, the emails and so on each become one group
 * of cards next to their icon. It restyles the rows upstream's layout has.
 */
object EscaleDetails {
    fun style(details: ViewGroup) {
        for (i in 0 until details.childCount) {
            val child = details.getChildAt(i)
            when {
                child.visibility != View.VISIBLE -> Unit
                child is LinearLayout && child.id != R.id.contact_actions_holder -> {
                    margins(child, top = 8, end = 12)
                    val rows = (0 until child.childCount).map(child::getChildAt).filter { it.visibility == View.VISIBLE }
                    rows.forEachIndexed { n, row ->
                        card(row, n == 0, n == rows.lastIndex)
                        if (n > 0) margins(row, top = 2)
                    }
                }
                child.id == R.id.contact_organization_company -> company(child, details.findViewById(R.id.contact_organization_job_position))
                child.id == R.id.contact_organization_job_position ->
                    company(details.findViewById(R.id.contact_organization_company), child)
                child is TextView -> { margins(child, top = 8, end = 12); card(child, first = true, last = true) }
            }
        }
    }

    /** The company and the job are two views but one group. */
    private fun company(company: View, job: View) {
        val both = company.visibility == View.VISIBLE && job.visibility == View.VISIBLE
        margins(company, top = 8, end = 12)
        card(company, first = true, last = !both)
        margins(job, top = if (both) 2 else 8, end = 12)
        card(job, first = !both, last = true)
    }

    private fun dp(view: View, v: Int) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), view.resources.displayMetrics).toInt()

    private fun margins(view: View, top: Int, end: Int = 0) {
        (view.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = dp(view, top)
            it.marginEnd = dp(view, end)
            view.layoutParams = it
        }
    }

    private fun card(row: View, first: Boolean, last: Boolean) {
        val outer = row.resources.getDimension(CommonsR.dimen.escale_corner_medium)
        val inner = row.resources.getDimension(CommonsR.dimen.escale_corner_extra_small)
        val radii = FloatArray(8) { if (if (it < 4) first else last) outer else inner }
        fun shape(color: Int) = GradientDrawable().apply { setColor(color); cornerRadii = radii }
        val ripple = ColorStateList.valueOf(row.context.getColor(CommonsR.color.you_ripple_color))
        row.background = RippleDrawable(ripple, shape(row.context.getColor(CommonsR.color.escale_surface_container)), shape(-1))
        row.setPaddingRelative(dp(row, 16), row.paddingTop, dp(row, 8), row.paddingBottom)
        row.minimumHeight = dp(row, 48)
    }
}
