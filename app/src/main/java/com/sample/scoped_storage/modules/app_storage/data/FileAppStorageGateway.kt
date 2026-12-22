package com.sample.scoped_storage.modules.app_storage.data

import android.content.Context
import android.os.Build
import android.os.StatFs
import android.os.storage.StorageManager
import com.sample.scoped_storage.core.data.SessionLogs
import com.sample.scoped_storage.core.utils.writeWithRollback
import com.sample.scoped_storage.modules.app_storage.domain.FileName
import com.sample.scoped_storage.modules.app_storage.domain.FileNameWithContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class FileAppStorageGateway(
    private val availableBytes: (File) -> Long,
    private val directory: () -> File?
) : AppStorageGateway {
    constructor(context: Context, directory: () -> File?) : this(
        availableBytes = { root -> context.availableBytesFor(root) },
        directory = directory
    )

    // Each volume has its own lock. A reader never sees a partially written log.
    private val lock = Mutex()

    private suspend fun <T> withRoot(action: (File) -> T): T = withContext(Dispatchers.IO) {
        lock.withLock {
            val root = directory()?.canonicalFile?.takeIf { it.isDirectory }
                ?: throw StorageUnavailableException()
            action(root)
        }
    }

    override suspend fun load(): StorageSnapshot = withRoot { root ->
        // Earlier versions stored logs alongside unrelated app files. Leave them in place.
        val legacy = root.listLogs(legacyName)
        val logs = root.logDirectory()
        val current = if (logs.exists()) {
            logs.listLogs(currentName)
        } else {
            emptyList()
        }
        StorageSnapshot((legacy + current).sortedBy { it.name }, availableBytes(root))
    }

    override suspend fun writeLog(session: SessionLogs): FileName = withRoot { root ->
        val bytes = session.logs.toByteArray(Charsets.UTF_8)
        if (availableBytes(root) < bytes.size) throw InsufficientSpaceException()
        val logs = root.logDirectory()
        if (!logs.isDirectory && !logs.mkdir() && !logs.isDirectory) throw StorageUnavailableException()

        // Reserve a unique name even for multiple saves in the same second.
        val base = "log " + session.time.replace(':', '-')
        require(currentName.matches("$base.txt"))
        var file = File(logs, "$base.txt")
        var number = 2
        while (!file.createNewFile()) {
            file = File(logs, "$base-${number++}.txt")
        }
        writeWithRollback(
            rollback = { if (!file.delete()) throw IOException("Could not remove incomplete log") }
        ) {
            file.writeBytes(bytes)
        }
        FileName(file.name)
    }

    override suspend fun openFile(fileName: String): FileNameWithContent = withRoot { root ->
        FileNameWithContent(fileName, root.findLog(fileName).readText())
    }

    override suspend fun removeFile(fileName: String) = withRoot { root ->
        if (!root.findLog(fileName).delete()) throw IOException("Could not delete log")
    }

    private fun File.logDirectory(): File {
        val logs = File(this, "logs")
        if (logs.canonicalFile != logs) throw StorageUnavailableException()
        return logs
    }

    private fun File.listLogs(pattern: Regex): List<FileName> {
        val entries = listFiles() ?: throw StorageUnavailableException()
        return entries.filter { pattern.matches(it.name) && it.isFile && it.canonicalFile == it }
            .map { FileName(it.name) }
    }

    private fun File.findLog(name: String): File {
        val file = when {
            legacyName.matches(name) -> File(this, name)
            currentName.matches(name) -> File(logDirectory(), name)
            else -> throw FileNotFoundException()
        }
        if (!file.isFile || file.canonicalFile != file) throw FileNotFoundException()
        return file
    }

    private companion object {
        const val DATE = """log \p{Nd}{2}\.\p{Nd}{2}\.\p{Nd}{4} """
        val legacyName = Regex("""${DATE}\p{Nd}{2}:\p{Nd}{2}:\p{Nd}{2}\.txt""")
        val currentName = Regex("""${DATE}\p{Nd}{2}-\p{Nd}{2}-\p{Nd}{2}(-[0-9]+)?\.txt""")
    }
}

// StorageManager includes reclaimable cache, but not every external volume has a UUID.
private fun Context.availableBytesFor(root: File): Long {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = getSystemService(StorageManager::class.java)
        if (manager != null) {
            try {
                return manager.getAllocatableBytes(manager.getUuidForPath(root))
            } catch (_: IOException) {
                // Fall back to the space currently available on this file system.
            }
        }
    }
    return StatFs(root.path).availableBytes
}
