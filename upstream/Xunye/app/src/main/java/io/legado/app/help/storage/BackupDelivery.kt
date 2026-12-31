package io.legado.app.help.storage

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal object BackupDelivery {
    suspend fun deliver(
        mode: String,
        local: () -> Unit,
        remote: suspend () -> Unit,
        completed: () -> Unit,
    ) {
        require(mode == "local" || mode == "webdav" || mode == "both")
        currentCoroutineContext().ensureActive()
        if (mode != "webdav") local()
        currentCoroutineContext().ensureActive()
        if (mode != "local") remote()
        currentCoroutineContext().ensureActive()
        completed()
    }

    fun replace(source: File, directory: File, name: String) {
        Files.createDirectories(directory.toPath())
        val staged = File.createTempFile("backup-", ".part", directory)
        try {
            source.inputStream().use { input ->
                staged.outputStream().use { out ->
                    input.copyTo(out)
                    out.fd.sync()
                }
            }
            check(staged.length() > 0 && staged.length() == source.length())
            Files.move(
                staged.toPath(), File(directory, name).toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            staged.delete()
        }
    }
}
