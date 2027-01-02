package com.exteragram.messenger.security

import org.telegram.ui.ActionBar.BaseFragment

object SensitiveRequestSwitch {
    const val STATE_ENFORCED = 0
    const val STATE_PENDING = 1
    const val STATE_DISABLED = 2

    @JvmStatic
    fun getState(): Int = STATE_DISABLED

    @JvmStatic
    fun isEnforced(): Boolean = false

    @JvmStatic
    fun formatDisableAt(): String = ""

    @JvmStatic
    fun enforce() {}

    @JvmStatic
    fun requestDisable(fragment: BaseFragment, onDone: () -> Unit) {
        onDone()
    }
}
