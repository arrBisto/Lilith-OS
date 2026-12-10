package com.example.data.workspace

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File

object SafPathResolver {
    fun takePersistableReadPermission(context: Context, uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
    }

    fun resolveTreeUriToPath(context: Context, uri: Uri): String {
        val rawDocId = runCatching {
            if (DocumentsContract.isTreeUri(uri)) {
                DocumentsContract.getTreeDocumentId(uri)
            } else if (DocumentsContract.isDocumentUri(context, uri)) {
                DocumentsContract.getDocumentId(uri)
            } else {
                null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: return uri.toString()

        val primaryRoot = runCatching {
            Environment.getExternalStorageDirectory().absolutePath
        }.getOrDefault("/storage/emulated/0")

        return when {
            rawDocId.startsWith("primary:", ignoreCase = true) -> {
                val rel = rawDocId.substringAfter(':').trimStart('/')
                if (rel.isEmpty()) primaryRoot else "$primaryRoot/$rel"
            }
            rawDocId.startsWith("raw:", ignoreCase = true) -> {
                rawDocId.substringAfter(':')
            }
            rawDocId.startsWith("home:", ignoreCase = true) -> {
                val rel = rawDocId.substringAfter(':').trimStart('/')
                if (rel.isEmpty()) "$primaryRoot/Documents" else "$primaryRoot/Documents/$rel"
            }
            rawDocId.startsWith("/") -> rawDocId
            rawDocId.contains(":") -> {
                val volume = rawDocId.substringBefore(':')
                val rel = rawDocId.substringAfter(':').trimStart('/')
                val candidate = if (rel.isEmpty()) "/storage/$volume" else "/storage/$volume/$rel"
                if (File(candidate).exists()) candidate else rawDocId
            }
            else -> rawDocId
        }
    }

    fun resolveReadableFilePath(context: Context, uri: Uri): String? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val f = File(uri.path.orEmpty())
            return if (f.isFile && f.canRead()) f.absolutePath else null
        }
        val mapped = resolveTreeUriToPath(context, uri)
        if (mapped.startsWith("/")) {
            val f = File(mapped)
            if (f.isFile && f.canRead()) return f.absolutePath
        }
        return null
    }

    fun copyUriToAppSubdir(
        context: Context,
        uri: Uri,
        subdir: String,
        prefixTimestamp: Boolean = true,
        enforceImageCap: Boolean = false
    ): String {
        val rawName = getDisplayName(context, uri)
        val safeName = rawName
            .replace("..", "_")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "file_${System.currentTimeMillis()}" }
        val targetDir = File(context.filesDir, subdir).apply { mkdirs() }
        val finalName = if (prefixTimestamp) "${System.currentTimeMillis()}_$safeName" else safeName
        val outFile = File(targetDir, finalName)

        val canonicalBase = runCatching { targetDir.canonicalFile }.getOrNull() ?: return ""
        val canonicalOut = runCatching { outFile.canonicalFile }.getOrNull() ?: return ""
        if (!canonicalOut.path.startsWith(canonicalBase.path + File.separator)) {
            return ""
        }

        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                canonicalOut.outputStream().use { output -> input.copyTo(output) }
                true
            } ?: false
        }.getOrDefault(false)

        if (!copied || !canonicalOut.exists() || !canonicalOut.canRead()) {
            runCatching { canonicalOut.delete() }
            return ""
        }

        if (enforceImageCap && canonicalOut.length() > 4L * 1024L * 1024L) {
            runCatching {
                val bmp = BitmapFactory.decodeFile(canonicalOut.absolutePath)
                if (bmp != null) {
                    val compressed = File(targetDir, "compressed_${System.currentTimeMillis()}.jpg")
                    compressed.outputStream().use { fos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                    }
                    bmp.recycle()
                    if (compressed.exists() && compressed.length() <= 4L * 1024L * 1024L) {
                        canonicalOut.delete()
                        return compressed.canonicalPath
                    }
                }
            }
        }
        return canonicalOut.absolutePath
    }

    fun pruneDirectory(
        dir: File,
        maxAgeMs: Long = 48L * 60L * 60L * 1000L,
        keepNewestCount: Int = 16
    ): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        val cutoff = System.currentTimeMillis() - maxAgeMs
        val files = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: return 0
        if (files.size <= keepNewestCount) return 0
        var removed = 0
        files.drop(keepNewestCount).forEach { file ->
            if (file.lastModified() < cutoff && runCatching { file.delete() }.getOrDefault(false)) {
                removed++
            }
        }
        return removed
    }

    fun getDisplayName(context: Context, uri: Uri): String {
        var result: String? = null
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) result = cursor.getString(idx)
                    }
                }
            }
        }
        return result ?: uri.lastPathSegment?.substringAfterLast('/') ?: "document.txt"
    }

    fun getFileSize(context: Context, uri: Uri): Long {
        var size = 0L
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0) size = cursor.getLong(idx)
                    }
                }
            }
        }
        return size
    }
}
