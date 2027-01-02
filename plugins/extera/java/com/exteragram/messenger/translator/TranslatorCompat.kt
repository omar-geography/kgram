package com.exteragram.messenger.translator

import android.content.Context
import org.telegram.messenger.TranslateController

object TranslatorUtils {
    @JvmStatic
    fun translate(text: String?, targetLang: String?, callback: ((String?) -> Unit)?) {
        callback?.invoke(text)
    }
}

object ChatTranslator {
    @JvmStatic
    fun showTranslationAlert(vararg args: Any?) {}
}
