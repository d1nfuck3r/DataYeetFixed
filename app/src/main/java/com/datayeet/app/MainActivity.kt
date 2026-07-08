package com.datayeet.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private var opMode = OpMode.COPY
    private val scope = MainScope()

    private lateinit var tvStatus: TextView
    private lateinit var btnRequestPerm: Button
    private lateinit var btnRefresh: Button
    private lateinit var etSrc: EditText
    private lateinit var btnPick: Button
    private lateinit var etDest: EditText
    private lateinit var tvPreview: TextView
    private lateinit var btnModeCopy: Button
    private lateinit var btnModeMove: Button
    private lateinit var btnYeet: Button
    private lateinit var btnList: Button
    private lateinit var tvLog: TextView

    private val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> refreshStatus() }

    private val filePicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val path = resolveRealPath(uri)
            if (path != null) etSrc.setText(path)
            else showLog("⚠️ resolve path ไม่ได้", error = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_datayeet)

        tvStatus       = findViewById(R.id.tvShizukuStatus)
        btnRequestPerm = findViewById(R.id.btnRequestPerm)
        btnRefresh     = findViewById(R.id.btnRefresh)
        etSrc          = findViewById(R.id.etSrcPath)
        btnPick        = findViewById(R.id.btnPickFile)
        etDest         = findViewById(R.id.etDestPath)
        tvPreview      = findViewById(R.id.tvPreview)
        btnModeCopy    = findViewById(R.id.btnModeCopy)
        btnModeMove    = findViewById(R.id.btnModeMove)
        btnYeet        = findViewById(R.id.btnYeet)
        btnList        = findViewById(R.id.btnList)
        tvLog          = findViewById(R.id.tvLog)

        Shizuku.addRequestPermissionResultListener(permListener)

        btnRefresh.setOnClickListener { refreshStatus() }
        btnRequestPerm.setOnClickListener { ShizukuHelper.requestPermission(200) }
        btnPick.setOnClickListener { filePicker.launch(arrayOf("*/*")) }
        btnModeCopy.setOnClickListener { setMode(OpMode.COPY) }
        btnModeMove.setOnClickListener { setMode(OpMode.MOVE) }
        btnYeet.setOnClickListener { execute() }
        btnList.setOnClickListener { listTarget() }

        etDest.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) = updatePreview()
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })

        refreshStatus()
        setMode(OpMode.COPY)
        updatePreview()
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(permListener)
        scope.cancel()
    }

    private fun refreshStatus() {
        val status = checkShizukuStatus()
        when (status) {
            ShizukuStatus.GRANTED -> {
                tvStatus.text = "✅ พร้อม"
                tvStatus.setTextColor(0xFF39FF6A.toInt())
                btnRequestPerm.visibility = View.GONE
            }
            ShizukuStatus.AVAILABLE -> {
                tvStatus.text = "⚠️ รอ permission"
                tvStatus.setTextColor(0xFFFFCC00.toInt())
                btnRequestPerm.visibility = View.VISIBLE
            }
            ShizukuStatus.OFFLINE -> {
                tvStatus.text = "❌ ไม่พบ / ไม่ทำงาน"
                tvStatus.setTextColor(0xFFFF3B55.toInt())
                btnRequestPerm.visibility = View.GONE
            }
        }
    }

    private fun setMode(mode: OpMode) {
        opMode = mode
        btnModeCopy.backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (mode == OpMode.COPY) 0xFF00E5FF.toInt() else 0xFF1E232B.toInt()
        )
        btnModeCopy.setTextColor(if (mode == OpMode.COPY) 0xFF0D0F12.toInt() else 0xFF6B7685.toInt())
        btnModeMove.backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (mode == OpMode.MOVE) 0xFF00E5FF.toInt() else 0xFF1E232B.toInt()
        )
        btnModeMove.setTextColor(if (mode == OpMode.MOVE) 0xFF0D0F12.toInt() else 0xFF6B7685.toInt())
    }

    private fun updatePreview() {
        val sub = etDest.text.toString()
        tvPreview.visibility = View.VISIBLE
        tvPreview.text = "→ ${ShizukuHelper.getFullBasePath()}/${sub.ifBlank { "<root>" }}"
    }

    private fun execute() {
        val src = etSrc.text.toString()
        val dest = etDest.text.toString()
        if (src.isBlank()) { showLog("❌ เลือกไฟล์ก่อน", error = true); return }
        if (!ShizukuHelper.isGranted()) { showLog("❌ Shizuku ยังไม่ได้ให้สิทธิ์", error = true); return }

        btnYeet.isEnabled = false
        btnYeet.text = "กำลังยิง..."

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                when (opMode) {
                    OpMode.COPY -> ShizukuHelper.copyFile(src, dest)
                    OpMode.MOVE -> ShizukuHelper.moveFile(src, dest)
                }
            }
            btnYeet.isEnabled = true
            btnYeet.text = "🚀 YEET"
            val msg = buildString {
                appendLine(if (result.success) "✅ สำเร็จ" else "❌ ล้มเหลว (exit ${result.exitCode})")
                if (result.stdout.isNotBlank()) appendLine("stdout: ${result.stdout}")
                if (result.stderr.isNotBlank()) appendLine("stderr: ${result.stderr}")
                appendLine("─".repeat(36))
                appendLine("src  → $src")
                appendLine("dest → ${ShizukuHelper.getFullBasePath()}/$dest")
            }
            showLog(msg, error = !result.success)
        }
    }

    private fun listTarget() {
        val sub = etDest.text.toString()
        if (!ShizukuHelper.isGranted()) { showLog("❌ Shizuku ยังไม่ได้ให้สิทธิ์", error = true); return }
        scope.launch {
            val result = withContext(Dispatchers.IO) { ShizukuHelper.listFiles(sub) }
            showLog(if (result.success) result.stdout else "❌ ${result.stderr}", error = !result.success)
        }
    }

    private fun showLog(msg: String, error: Boolean = false) {
        tvLog.visibility = View.VISIBLE
        tvLog.text = msg.trim()
        tvLog.setTextColor(
            when {
                msg.startsWith("✅") -> 0xFF39FF6A.toInt()
                error || msg.startsWith("❌") -> 0xFFFF3B55.toInt()
                else -> 0xFFEAEDF2.toInt()
            }
        )
    }

    private fun resolveRealPath(uri: Uri): String? {
        if (uri.scheme == "file") return uri.path
        return try {
            val fileName = contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                c.moveToFirst(); c.getString(idx)
            } ?: "file"
            val out = cacheDir.resolve(fileName)
            contentResolver.openInputStream(uri)?.use { it.copyTo(out.outputStream()) }
            out.absolutePath
        } catch (e: Exception) { null }
    }
}

enum class OpMode { COPY, MOVE }
enum class ShizukuStatus { OFFLINE, AVAILABLE, GRANTED }

fun checkShizukuStatus(): ShizukuStatus = try {
    when {
        !Shizuku.pingBinder() -> ShizukuStatus.OFFLINE
        ShizukuHelper.isGranted() -> ShizukuStatus.GRANTED
        else -> ShizukuStatus.AVAILABLE
    }
} catch (e: Exception) { ShizukuStatus.OFFLINE }
