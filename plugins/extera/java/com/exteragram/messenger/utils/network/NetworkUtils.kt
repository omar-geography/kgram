package com.exteragram.messenger.utils.network

import okhttp3.OkHttpClient
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import java.util.concurrent.TimeUnit

object ExteraHttpClient {
    @JvmStatic
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}

object RemoteUtils {
    @JvmStatic
    fun searchMessages(
        account: Int,
        limit: Int,
        query: String?,
        filter: TLRPC.MessagesFilter?,
        callback: (TLObject?, TLRPC.TL_error?) -> Unit
    ) {
        val req = TLRPC.TL_messages_searchGlobal().apply {
            q = query ?: ""
            this.filter = filter ?: TLRPC.TL_inputMessagesFilterDocument()
            offset_rate = 0
            offset_peer = TLRPC.TL_inputPeerEmpty()
            offset_id = 0
            this.limit = limit
        }
        ConnectionsManager.getInstance(account).sendRequest(req) { response, error ->
            callback(response, error)
        }
    }
}
