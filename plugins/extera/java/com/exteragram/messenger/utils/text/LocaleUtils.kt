package com.exteragram.messenger.utils.text

import android.content.Context
import android.text.Html
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ClickableSpan
import android.view.View
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory

object LocaleUtils {
    @JvmStatic
    fun formatWithUsernames(text: CharSequence?, fragment: BaseFragment? = null, onDismiss: (() -> Unit)? = null): CharSequence {
        if (text == null) return ""
        val ssb = SpannableStringBuilder(text)
        val regex = Regex("@([A-Za-z0-9_]{3,32})")
        for (match in regex.findAll(ssb)) {
            val username = match.groupValues[1]
            ssb.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) {
                    onDismiss?.invoke()
                    if (fragment != null) {
                        MessagesController.getInstance(UserConfig.selectedAccount).openByUserName(username, fragment, 0)
                    } else {
                        Browser.openUrl(widget.context, "https://t.me/$username")
                    }
                }
            }, match.range.first, match.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return ssb
    }

    @JvmStatic
    fun fullyFormatText(text: CharSequence?, fragment: BaseFragment? = null, onDismiss: (() -> Unit)? = null): CharSequence {
        if (text == null) return ""
        return formatWithUsernames(text, fragment, onDismiss)
    }

    @JvmStatic
    fun formatWithHtmlURLs(html: String?): CharSequence {
        if (html == null) return ""
        @Suppress("DEPRECATION")
        return Html.fromHtml(html)
    }

    @JvmStatic
    fun replaceArrows(context: Context?, text: CharSequence?, resId: Int): CharSequence {
        return text ?: ""
    }

    @JvmStatic
    fun createCopySpan(fragment: BaseFragment?): ClickableSpan {
        return object : ClickableSpan() {
            override fun onClick(widget: View) {
                if (fragment != null) {
                    BulletinFactory.of(fragment).createCopyBulletin(LocaleController.getString(org.telegram.messenger.R.string.TextCopied)).show()
                }
            }
        }
    }
}
