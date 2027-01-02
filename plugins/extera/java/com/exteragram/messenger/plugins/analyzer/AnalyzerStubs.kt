package com.exteragram.messenger.plugins.analyzer

object AnalyzerUpdate {
    const val enabled = false
}

object AnalyzerUpdater {
    enum class Status { IDLE, CHECKING, LOADING, CURRENT, FAILED }
    var status: Status = Status.IDLE
    @JvmStatic fun check(force: Boolean = false) {}
    @JvmStatic fun clearResult() {}
    @JvmStatic fun installMissing(callback: (Boolean) -> Unit) = callback(false)
}

class AnalyzerReport(val sha256: String = "")

object PluginAnalyzer {
    data class Request(val filePath: String, val name: String, val previousPath: String? = null)
    data class UpdateInfo(val version: String? = null, val pending: Boolean = false, val installed: Boolean = false)
    interface Task { fun cancel() }
    sealed class Result {
        data class Failure(val reason: String = "") : Result()
        data class Success(val report: AnalyzerReport = AnalyzerReport()) : Result()
    }
    @JvmStatic fun getUpdateInfo(callback: (UpdateInfo) -> Unit) = callback(UpdateInfo())
    @JvmStatic fun analyze(request: Request, callback: (Result) -> Unit): Task? {
        callback(Result.Failure("Disabled"))
        return null
    }
}
