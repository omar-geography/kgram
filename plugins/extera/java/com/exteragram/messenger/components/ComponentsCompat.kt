package com.exteragram.messenger.components

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.CheckBox2
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RLottieImageView

class CheckBoxRow(
    context: Context,
    text: CharSequence,
    initialChecked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)? = null
) : LinearLayout(context) {
    private var checked = initialChecked
    private val checkBox = CheckBox2(context, 21).apply {
        setDrawUnchecked(true)
        setDrawBackgroundAsArc(10)
        setColor(Theme.key_radioBackgroundChecked, Theme.key_checkboxDisabled, Theme.key_checkboxCheck)
        setChecked(initialChecked, false)
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(10f), AndroidUtilities.dp(16f), AndroidUtilities.dp(10f))
        addView(checkBox, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 0, 0, 12, 0))
        val tv = TextView(context).apply {
            this.text = text
            textSize = 15f
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        }
        addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        setOnClickListener {
            checked = !checked
            checkBox.setChecked(checked, true)
            onCheckedChange?.invoke(checked)
        }
    }

    fun isChecked(): Boolean = checked
}

open class EmptyStateView(
    context: Context,
    resourcesProvider: Theme.ResourcesProvider? = null
) : LinearLayout(context) {
    private val imageView = RLottieImageView(context)
    private val titleView = TextView(context).apply {
        textSize = 18f
        gravity = Gravity.CENTER
        typeface = AndroidUtilities.bold()
        setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider))
    }
    private val subtitleView = TextView(context).apply {
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider))
    }
    private val buttonView = TextView(context).apply {
        textSize = 14f
        gravity = Gravity.CENTER
        typeface = AndroidUtilities.bold()
        setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider))
        background = Theme.createSimpleSelectorRoundRectDrawable(
            AndroidUtilities.dp(8f),
            Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider),
            Theme.getColor(Theme.key_featuredStickers_addButtonPressed, resourcesProvider)
        )
        setPadding(AndroidUtilities.dp(20f), AndroidUtilities.dp(10f), AndroidUtilities.dp(20f), AndroidUtilities.dp(10f))
        visibility = GONE
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(AndroidUtilities.dp(32f), AndroidUtilities.dp(24f), AndroidUtilities.dp(32f), AndroidUtilities.dp(24f))
        addView(imageView, LayoutHelper.createLinear(96, 96, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 12))
        addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 6))
        addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16))
        addView(buttonView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
    }

    fun setAnimation(resId: Int, size: Int) {
        imageView.setAnimation(resId, size, size)
        imageView.playAnimation()
    }

    fun setTitle(title: CharSequence?) { titleView.text = title }
    fun setText(text: CharSequence?) { subtitleView.text = text }
    fun setButton(text: CharSequence?, onClick: () -> Unit) {
        buttonView.text = text
        buttonView.visibility = VISIBLE
        buttonView.setOnClickListener { onClick() }
    }
}
