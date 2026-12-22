package com.sample.scoped_storage.modules.app_storage.data

import com.sample.scoped_storage.core.data.SessionLogs
import com.sample.scoped_storage.modules.app_storage.domain.FileName
import com.sample.scoped_storage.modules.app_storage.domain.FileNameWithContent
import java.io.IOException

interface AppStorageGateway {
    suspend fun load(): StorageSnapshot
    suspend fun writeLog(session: SessionLogs): FileName
    suspend fun openFile(fileName: String): FileNameWithContent
    suspend fun removeFile(fileName: String)
}

data class StorageSnapshot(val files: List<FileName>, val availableBytes: Long)

class StorageUnavailableException : IOException("Log directory unavailable")
class InsufficientSpaceException : IOException("Insufficient space for log")
