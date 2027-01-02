package com.exteragram.messenger.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ClickableSpan
import android.view.View
import okhttp3.OkHttpClient
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.concurrent.TimeUnit

object AppUtils {
    @JvmStatic
    fun log(msg: String?) {
        if (msg != null) FileLog.d(msg)
    }

    @JvmStatic
    fun log(t: Throwable?) {
        if (t != null) FileLog.e(t)
    }

    @JvmStatic
    fun log(msg: String?, t: Throwable?) {
        FileLog.e(msg ?: "", t)
    }

    @JvmStatic
    fun stackTraceToString(t: Throwable?): String {
        if (t == null) return ""
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }

    @JvmStatic
    fun compareVersions(op: String, v1: String, v2: String): Boolean {
        val a = v1.replace(Regex("[^0-9.]"), "").split(".").filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val b = v2.replace(Regex("[^0-9.]"), "").split(".").filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val max = maxOf(a.size, b.size)
        var cmp = 0
        for (i in 0 until max) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) {
                cmp = av.compareTo(bv)
                break
            }
        }
        return when (op) {
            ">", "gt" -> cmp > 0
            ">=", "ge" -> cmp >= 0
            "<", "lt" -> cmp < 0
            "<=", "le" -> cmp <= 0
            "==", "=" -> cmp == 0
            "!=" -> cmp != 0
            else -> false
        }
    }
}

object IntentsController {
    @JvmStatic
    fun getInstance(): IntentsController = this

    fun openUrl(context: Context?, url: String?) {
        if (context != null && !url.isNullOrEmpty()) {
            Browser.openUrl(context, url)
        }
    }
}

object MarkdownUtils {
    @JvmStatic
    fun appendPreformattedBlocks(
        blocks: MutableList<CharSequence>?,
        text: String?,
        lang: String?,
        maxLen: Int
    ) {
        if (blocks == null || text == null) return
        if (text.length <= maxLen) {
            blocks.add(text)
            return
        }
        var i = 0
        while (i < text.length) {
            val end = minOf(i + maxLen, text.length)
            blocks.add(text.substring(i, end))
            i = end
        }
    }
}
