package com.exteragram.messenger.preferences

import android.content.Context
import android.view.View
import org.telegram.messenger.LocaleController
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.UniversalRecyclerView

open class BasePreferencesActivity : BaseFragment() {
    lateinit var listView: UniversalRecyclerView

    protected open fun getTitle(): String = ""

    protected open fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {}

    protected open fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {}

    protected open fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean = false

    override fun createView(context: Context): View {
        actionBar.setBackButtonImage(org.telegram.messenger.R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(true)
        actionBar.setTitle(getTitle())
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                if (id == -1) finishFragment()
            }
        })

        listView = UniversalRecyclerView(
            this,
            { items, adapter -> fillItems(items, adapter) },
            { item, view, position, x, y -> onClick(item, view, position, x, y) },
            { item, view, position, x, y -> onLongClick(item, view, position, x, y) }
        )
        listView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
        fragmentView = listView
        return listView
    }
}
