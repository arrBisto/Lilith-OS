package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

class LilithAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (serviceRef?.get() === this) {
            serviceRef = null
        }
        super.onDestroy()
    }

    fun dumpActiveWindowTree(maxNodes: Int = 65): String {
        val root = rootInActiveWindow ?: return "No active accessibility window tree available."
        val lines = mutableListOf<String>()
        val rect = Rect()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || lines.size >= maxNodes) return
            node.getBoundsInScreen(rect)
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val id = node.viewIdResourceName?.substringAfterLast('/')?.trim().orEmpty()
            if (text.isNotEmpty() || desc.isNotEmpty() || node.isClickable) {
                val label = when {
                    text.isNotEmpty() -> "\"$text\""
                    desc.isNotEmpty() -> "desc=\"$desc\""
                    id.isNotEmpty() -> "id=$id"
                    else -> node.className?.toString()?.substringAfterLast('.') ?: "View"
                }
                val flags = buildList {
                    if (node.isClickable) add("click")
                    if (node.isEditable) add("edit")
                    if (node.isScrollable) add("scroll")
                }.joinToString(",")
                val indent = "  ".repeat(depth.coerceAtMost(4))
                lines += "$indent[$label @ (${rect.centerX()},${rect.centerY()}) ${if (flags.isNotEmpty()) "{$flags}" else ""}]"
            }
            for (i in 0 until node.childCount) {
                if (lines.size >= maxNodes) break
                traverse(node.getChild(i), depth + 1)
            }
        }

        traverse(root, 0)
        return if (lines.isEmpty()) {
            "Window active (${root.packageName}), no readable text/clickable nodes found."
        } else {
            "Package: ${root.packageName}\n" + lines.joinToString("\n")
        }
    }

    suspend fun dispatchTap(x: Float, y: Float): Boolean {
        if (x < 0f || y < 0f) return false
        return withTimeoutOrNull(3000L) {
            suspendCancellableCoroutine { cont ->
                val path = Path().apply { moveTo(x, y) }
                val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
                val gesture = GestureDescription.Builder().addStroke(stroke).build()
                val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                }, null)
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false
    }

    suspend fun captureScreenshotPng(targetFile: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return withTimeoutOrNull(4500L) {
            suspendCancellableCoroutine { cont ->
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val hwBuffer = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            var saved = false
                            try {
                                val hwBitmap = Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                                if (hwBitmap != null) {
                                    val soft = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                    hwBitmap.recycle()
                                    if (soft != null) {
                                        targetFile.parentFile?.mkdirs()
                                        FileOutputStream(targetFile).use { out ->
                                            soft.compress(Bitmap.CompressFormat.PNG, 90, out)
                                        }
                                        soft.recycle()
                                        saved = targetFile.exists() && targetFile.length() > 0L
                                    }
                                }
                            } catch (_: Throwable) {
                                saved = false
                            } finally {
                                runCatching { hwBuffer.close() }
                            }
                            if (cont.isActive) cont.resume(saved)
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                )
            }
        } ?: false
    }

    companion object {
        @Volatile
        private var serviceRef: WeakReference<LilithAccessibilityService>? = null

        fun current(): LilithAccessibilityService? = serviceRef?.get()

        fun isEnabledInSettings(context: Context): Boolean {
            if (current() != null) return true
            val expected = ComponentName(context, LilithAccessibilityService::class.java).flattenToString()
            val enabled = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            }.getOrNull().orEmpty()
            return enabled.contains(expected)
        }

        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }

        suspend fun resolveScreenshotTarget(context: Context): File = withContext(Dispatchers.IO) {
            val brainTmp = File("/tmp/lilith_os/screen_capture.png")
            val canWriteTmp = runCatching {
                brainTmp.parentFile?.mkdirs()
                brainTmp.parentFile?.canWrite() == true
            }.getOrDefault(false)
            if (canWriteTmp) {
                brainTmp
            } else {
                File(context.filesDir, "lilith_os/screen_capture.png").apply {
                    parentFile?.mkdirs()
                }
            }
        }
    }
}
