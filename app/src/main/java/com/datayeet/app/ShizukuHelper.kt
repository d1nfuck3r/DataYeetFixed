package com.datayeet.app

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

object ShizukuHelper {

    private const val TARGET_PKG = "com.android.thememanager"
    private const val BASE_DEST = "files/MIUI/theme/.data"

    fun isAvailable(): Boolean = try { Shizuku.pingBinder() } catch (e: Exception) { false }

    fun isGranted(): Boolean = try {
        isAvailable() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (e: Exception) { false }

    fun requestPermission(requestCode: Int = 100) = Shizuku.requestPermission(requestCode)

    fun getTargetPkg() = TARGET_PKG
    fun getBaseDest() = BASE_DEST
    fun getFullBasePath() = "/sdcard/Android/data/$TARGET_PKG/$BASE_DEST"

    fun copyFile(src: String, destRelPath: String): ShellResult {
        val dest = buildDest(destRelPath)
        return runShell("mkdir -p \"$(dirname \"$dest\")\" && cp -f \"$src\" \"$dest\"")
    }

    fun moveFile(src: String, destRelPath: String): ShellResult {
        val dest = buildDest(destRelPath)
        return runShell("mkdir -p \"$(dirname \"$dest\")\" && mv -f \"$src\" \"$dest\"")
    }

    fun listFiles(subPath: String = ""): ShellResult {
        val path = if (subPath.isBlank()) getFullBasePath() else "${getFullBasePath()}/$subPath"
        return runShell("ls -la \"$path\" 2>&1")
    }

    private fun buildDest(rel: String): String {
        val base = getFullBasePath()
        return if (rel.isBlank()) base else "$base/$rel"
    }

    private fun runShell(cmd: String): ShellResult = try {
        val process = Shizuku.newProcess(arrayOf("sh", "-c", cmd), null, null)
        val stdout = process.inputStream.bufferedReader().readText().trim()
        val stderr = process.errorStream.bufferedReader().readText().trim()
        val exit = process.waitFor()
        ShellResult(exit == 0, stdout, stderr, exit)
    } catch (e: Exception) {
        ShellResult(false, "", e.message ?: "error", -1)
    }
}

data class ShellResult(val success: Boolean, val stdout: String, val stderr: String, val exitCode: Int)
