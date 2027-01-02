package com.exteragram.messenger.plugins.ui.components

import android.content.Context
import android.widget.FrameLayout
import com.exteragram.messenger.plugins.analyzer.AnalyzerReport
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme

class PluginAnalysisSection(
    context: Context,
    resourcesProvider: Theme.ResourcesProvider? = null
) : FrameLayout(context) {
    val isMissing: Boolean = false
    fun setDownloading() {}
    fun setLoading() {}
    fun setResult(report: AnalyzerReport?, fragment: BaseFragment?) {}
    fun setError(reason: String?) {}
    fun reset() {}
}

object AnalyzerUpdateAlert {
    @JvmStatic
    fun show(vararg args: Any?) {}
}
