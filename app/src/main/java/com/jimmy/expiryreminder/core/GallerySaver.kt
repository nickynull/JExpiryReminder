package com.jimmy.expiryreminder.core

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 把应用内部图片保存到系统相册（Pictures/JExpiryReminder 相簿）。
 *
 * 直接复制源文件字节流，不重新编码，保真且不额外占内存。
 * 调用方传入的 [source] 必须存在——查看器里的图片来自 [ImageStore]，均已落盘。
 */
object GallerySaver {

    /** 保存结果。NeedPermission 仅会在 API 26–28 出现，调用方需申请权限后重试。 */
    enum class Result { Success, Failed, NeedPermission }

    private const val ALBUM = "JExpiryReminder"

    /** 是否在保存到相册前需要运行时申请 WRITE_EXTERNAL_STORAGE（仅 API 26–28）。 */
    fun needsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED

    /** 需要申请的权限名（仅 API 26–28 有意义）。 */
    const val STORAGE_PERMISSION: String = Manifest.permission.WRITE_EXTERNAL_STORAGE

    suspend fun save(context: Context, source: File): Result = withContext(Dispatchers.IO) {
        if (!source.exists()) return@withContext Result.Failed
        val name = "JExpiryReminder_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date()) + ".jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveModern(context, source, name)
        } else {
            saveLegacy(context, source, name)
        }
    }

    /** API 29+：MediaStore + RELATIVE_PATH 相簿，写入期间 IS_PENDING=1，免权限。 */
    private fun saveModern(context: Context, source: File, name: String): Result {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = try {
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        } catch (_: Exception) {
            null
        } ?: return Result.Failed
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { it.copyTo(out) }
            } ?: return Result.Failed
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            context.contentResolver.update(uri, done, null, null)
            Result.Success
        } catch (_: Exception) {
            try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
            Result.Failed
        }
    }

    /** API 26–28：需要 WRITE_EXTERNAL_STORAGE，写公共目录后插入 MediaStore。 */
    private fun saveLegacy(context: Context, source: File, name: String): Result {
        if (context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) return Result.NeedPermission
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM,
        )
        if (!dir.exists() && !dir.mkdirs()) return Result.Failed
        val dest = File(dir, name)
        return try {
            source.copyTo(dest, overwrite = true)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DATA, dest.absolutePath)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
            }
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return Result.Failed
            Result.Success
        } catch (_: Exception) {
            dest.delete()
            Result.Failed
        }
    }
}
