package com.exteragram.messenger.preferences.utils

import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory

class SettingsRegistry {
    fun onSettingNotFound(fragment: BaseFragment?) {
        if (fragment != null) {
            BulletinFactory.of(fragment).createErrorBulletin("Setting not found").show()
        }
    }

    companion object {
        const val SHRUG_MAN = "¯\\_(ツ)_/¯"
        const val deeplinkPrefix = "extera"
        const val deeplinkPluginIdQueryKey = "plugin"
        const val deeplinkSettingQueryKey = "setting"
        private val instance = SettingsRegistry()

        @JvmStatic
        fun getInstance(): SettingsRegistry = instance
    }
}
