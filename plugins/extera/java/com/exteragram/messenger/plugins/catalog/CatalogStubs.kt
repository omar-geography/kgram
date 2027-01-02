package com.exteragram.messenger.plugins.catalog

import android.content.Context
import org.telegram.ui.ActionBar.BaseFragment

object PluginRepositoryLinks {
    @JvmStatic
    fun handleLink(fragment: BaseFragment?, url: String?): Boolean = false
}

object PluginCatalogController {
    @JvmStatic
    fun getInstance(): PluginCatalogController = this
}
