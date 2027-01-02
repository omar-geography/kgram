package com.exteragram.messenger.utils.chats

import org.telegram.messenger.FileLoader
import org.telegram.messenger.MessageObject
import org.telegram.messenger.UserConfig
import java.io.File

class ChatUtils {
    fun getPathToMessage(messageObject: MessageObject?): String? {
        if (messageObject == null) return null
        val attach = messageObject.messageOwner?.attachPath
        if (!attach.isNullOrEmpty() && File(attach).exists()) {
            return attach
        }
        val doc = messageObject.document ?: return null
        val file = FileLoader.getInstance(UserConfig.selectedAccount).getPathToAttach(doc, true)
        return if (file != null && file.exists()) file.absolutePath else null
    }

    companion object {
        private val instance = ChatUtils()

        @JvmStatic
        fun getInstance(): ChatUtils = instance
    }
}
