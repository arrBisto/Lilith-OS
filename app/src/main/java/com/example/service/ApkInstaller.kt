package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

sealed interface ApkInstallOutcome {
    data class LaunchedInstaller(val apkName: String) : ApkInstallOutcome
    data class PermissionRequired(val message: String) : ApkInstallOutcome
    data class Failed(val reason: String) : ApkInstallOutcome
}

object ApkInstaller {
    fun installApk(context: Context, rawApkPath: String): ApkInstallOutcome {
        val clean = rawApkPath.trim()
        if (clean.isBlank() || clean.contains("..")) {
            return ApkInstallOutcome.Failed("Invalid APK path.")
        }
        val apkFile = File(clean)
        if (!apkFile.exists() || !apkFile.isFile || !apkFile.extension.equals("apk", ignoreCase = true)) {
            return ApkInstallOutcome.Failed("APK file not found: ${apkFile.name}")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
            }
            return ApkInstallOutcome.PermissionRequired(
                "Grant 'Install unknown apps' permission for Lilith-OS, then tap Install APK again."
            )
        }

        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            ApkInstallOutcome.LaunchedInstaller(apkFile.name)
        }.getOrElse { err ->
            ApkInstallOutcome.Failed(err.localizedMessage ?: "Failed to launch Android package installer")
        }
    }
}
