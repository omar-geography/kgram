@file:JvmName("ExteraConfig")

package com.exteragram.messenger

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.CheckBox2
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RLottieImageView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.UniversalRecyclerView
import java.io.File
import java.util.concurrent.TimeUnit

const val PLACEHOLDERS = " • "

enum class TabIconsMode {
    DEFAULT,
    TEXT_ONLY,
    ICONS_ONLY
}

val preferences: SharedPreferences
    get() = ApplicationLoader.applicationContext.getSharedPreferences("exteraconfig", Context.MODE_PRIVATE)

val editor: SharedPreferences.Editor
    get() = preferences.edit()

var pluginsEngine: Boolean
    get() = preferences.getBoolean("pluginsEngine", true)
    set(value) { editor.putBoolean("pluginsEngine", value).apply() }

var pluginsDevMode: Boolean
    get() = preferences.getBoolean("pluginsDevMode", false)
    set(value) { editor.putBoolean("pluginsDevMode", value).apply() }

var pluginsSafeMode: Boolean
    get() = preferences.getBoolean("pluginsSafeMode", false)
    set(value) { editor.putBoolean("pluginsSafeMode", value).apply() }

var pluginsDisableArtOpts: Boolean
    get() = preferences.getBoolean("pluginsDisableArtOpts", false)
    set(value) { editor.putBoolean("pluginsDisableArtOpts", value).apply() }

var pluginsCompactView: Boolean
    get() = preferences.getBoolean("pluginsCompactView", false)
    set(value) { editor.putBoolean("pluginsCompactView", value).apply() }

var pluginsDebugConsole: Boolean
    get() = preferences.getBoolean("pluginsDebugConsole", false)
    set(value) { editor.putBoolean("pluginsDebugConsole", value).apply() }

var pluginsStaticAnalysis: Boolean
    get() = preferences.getBoolean("pluginsStaticAnalysis", false)
    set(value) { editor.putBoolean("pluginsStaticAnalysis", value).apply() }

var pluginsUnknownSources: Boolean
    get() = preferences.getBoolean("pluginsUnknownSources", true)
    set(value) { editor.putBoolean("pluginsUnknownSources", value).apply() }

var pluginsPySdkAutoUpdate: Boolean
    get() = preferences.getBoolean("pluginsPySdkAutoUpdate", false)
    set(value) { editor.putBoolean("pluginsPySdkAutoUpdate", value).apply() }

var pluginsPySdkBetaVersions: Boolean
    get() = preferences.getBoolean("pluginsPySdkBetaVersions", false)
    set(value) { editor.putBoolean("pluginsPySdkBetaVersions", value).apply() }

var sdkUpdateScheduleTimestamp: Long
    get() = preferences.getLong("sdkUpdateScheduleTimestamp", 0L)
    set(value) { editor.putLong("sdkUpdateScheduleTimestamp", value).apply() }

var pinnedPlugins: Set<String>
    get() = preferences.getStringSet("pinnedPlugins", emptySet()) ?: emptySet()
    set(value) { editor.putStringSet("pinnedPlugins", value).apply() }

val sectionsSeparatedHeaders: Boolean
    get() = false

fun getAvatarCorners(size: Float): Float = size * 0.5f
fun getAvatarCorners(size: Float, forceSquare: Boolean): Float = if (forceSquare) AndroidUtilities.dp(8f).toFloat() else size * 0.5f
fun getSectionRadiusDp(): Float = 16f
