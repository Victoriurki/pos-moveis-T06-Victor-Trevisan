package br.com.trevisansystems.billsplit.ui

import androidx.core.view.ContentInfoCompat
import androidx.core.view.ViewCompat
import android.content.Context
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Filter
import android.widget.TextView
import androidx.annotation.StringRes
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.ui.motion.Motion

@StringRes
fun AppError.messageRes(): Int = when (this) {
    AppError.EMPTY_NAME -> R.string.error_empty_name
    AppError.PERSON_ALREADY_REGISTERED -> R.string.error_person_already_registered
    AppError.INVALID_AMOUNT -> R.string.error_invalid_amount
    AppError.DESCRIPTION_TOO_LONG -> R.string.error_description_too_long
    AppError.PAYER_REQUIRED -> R.string.error_payer_required
    AppError.RATE_UNAVAILABLE -> R.string.error_rate_unavailable
    AppError.STORAGE_FAILURE -> R.string.error_storage_failure
}

/**
 * Pasting is blocked (SDD input-safety): content from the clipboard or from drag and drop is dropped, text
 * or not (a copied image or link would otherwise land as text). Typing, autofill and the keyboard's own
 * input still go through; the keyboard's clipboard chip arrives as typing and is not blocked.
 */
fun TextView.blockPaste() {
    ViewCompat.setOnReceiveContentListener(this, PASTE_MIME_TYPES) { _, payload ->
        val source = payload.source
        if (source == ContentInfoCompat.SOURCE_CLIPBOARD || source == ContentInfoCompat.SOURCE_DRAG_AND_DROP) null else payload
    }
}

private val PASTE_MIME_TYPES = arrayOf("text/*", "image/*", "video/*", "audio/*", "application/*")

/** Brutalist feedback strip: drops in with a hard offset instead of a fade. */
fun TextView.showFeedback(message: CharSequence) {
    text = message
    visibility = View.VISIBLE
    if (Motion.enabled(context)) {
        translationY = -resources.getDimension(R.dimen.feedback_drop)
        animate().translationY(0f).setDuration(160).start()
    }
}

/**
 * The ViewModel already filters suggestions by "contains" (SDD 3.2). ArrayAdapter's own filter
 * matches word prefixes only and would drop "Pedro Lima" for "ma", so this adapter never filters.
 */
class PassThroughAdapter(context: Context) : ArrayAdapter<String>(context, R.layout.item_choice) {

    /** Written on the main thread, read by the filter's worker thread. */
    @Volatile private var snapshot: List<String> = emptyList()

    private val passThrough = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            val items = snapshot
            return FilterResults().also { it.values = items; it.count = items.size }
        }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) = notifyDataSetChanged()
    }

    override fun getFilter(): Filter = passThrough

    fun replaceAll(items: List<String>) {
        snapshot = items.toList()
        setNotifyOnChange(false)
        clear()
        addAll(items)
        notifyDataSetChanged()
    }
}
