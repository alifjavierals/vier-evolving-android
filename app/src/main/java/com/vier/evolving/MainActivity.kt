package com.vier.evolving

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.webkit.GeolocationPermissions
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var cameraPhotoUri: Uri? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback ?: return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            val dataUri = result.data?.data
            val finalUri = dataUri ?: cameraPhotoUri
            if (finalUri != null) {
                callback.onReceiveValue(arrayOf(finalUri))
            } else {
                callback.onReceiveValue(null)
            }
        } else {
            callback.onReceiveValue(null)
        }
        filePathCallback = null
        cameraPhotoUri = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        requestRuntimePermissions()

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            setGeolocationEnabled(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = userAgentString.replace("; wv", "")
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                return false
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, true, false)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback
                cameraPhotoUri = null

                val options = arrayOf("📸 Buka Kamera (Cekrek Langsung)", "🖼️ Pilih dari Galeri")
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Pilih Sumber Foto")
                    .setItems(options) { _, which ->
                        if (which == 0) {
                            launchDirectCamera()
                        } else {
                            launchGalleryPicker()
                        }
                    }
                    .setOnCancelListener {
                        this@MainActivity.filePathCallback?.onReceiveValue(null)
                        this@MainActivity.filePathCallback = null
                        cameraPhotoUri = null
                    }
                    .show()
                return true
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })

        val savedUrl = getSavedWebAppUrl(this)
        if (savedUrl.isBlank()) {
            showUrlSetupDialog(force = true)
        } else {
            webView.loadUrl(savedUrl)
        }
    }

    override fun onPause() {
        super.onPause()
        triggerWidgetRefresh(this)
    }

    private fun launchDirectCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Izinkan akses Kamera dulu lalu coba lagi", Toast.LENGTH_SHORT).show()
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 102)
            filePathCallback?.onReceiveValue(null)
            filePathCallback = null
            return
        }
        try {
            val photoFile = File.createTempFile("vier_cam_", ".jpg", cacheDir)
            val uri = FileProvider.getUriForFile(
                this,
                "${applicationContext.packageName}.fileprovider",
                photoFile
            )
            cameraPhotoUri = uri
            val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                clipData = ClipData.newRawUri("photo", uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            fileChooserLauncher.launch(camIntent)
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal membuka kamera: ${e.message}", Toast.LENGTH_SHORT).show()
            filePathCallback?.onReceiveValue(null)
            filePathCallback = null
            cameraPhotoUri = null
        }
    }

    private fun launchGalleryPicker() {
        try {
            val galleryIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            fileChooserLauncher.launch(galleryIntent)
        } catch (e: Exception) {
            filePathCallback?.onReceiveValue(null)
            filePathCallback = null
        }
    }

    private fun requestRuntimePermissions() {
        val perms = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val needed = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 101)
        }
    }

    private fun showUrlSetupDialog(force: Boolean) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 36, 56, 16)
        }
        val info = TextView(this).apply {
            text = "Tempel URL Web App Google Apps Script kamu (yang berakhiran /exec):"
            textSize = 13f
        }
        val input = EditText(this).apply {
            hint = "https://script.google.com/macros/s/.../exec"
            setText(getSavedWebAppUrl(this@MainActivity))
            isSingleLine = true
        }
        layout.addView(info)
        layout.addView(input)

        val builder = AlertDialog.Builder(this)
            .setTitle("Hubungkan Vier Evolving")
            .setView(layout)
            .setCancelable(!force)
            .setPositiveButton("Simpan & Buka") { _, _ ->
                val url = input.text.toString().trim()
                if (url.startsWith("http")) {
                    saveWebAppUrl(this, url)
                    webView.loadUrl(url)
                    triggerWidgetRefresh(this)
                } else {
                    Toast.makeText(this, "URL harus diawali https://", Toast.LENGTH_SHORT).show()
                    showUrlSetupDialog(force)
                }
            }
        if (!force) {
            builder.setNegativeButton("Batal", null)
        }
        builder.show()
    }

    companion object {
        const val PREFS_NAME = "vier_evolving_prefs"
        const val KEY_URL = "webapp_url"

        fun getSavedWebAppUrl(context: Context): String {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_URL, "") ?: ""
        }

        fun saveWebAppUrl(context: Context, url: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_URL, url)
                .apply()
        }

        fun triggerWidgetRefresh(context: Context) {
            val intent = Intent(context, VierWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                val ids = AppWidgetManager.getInstance(context)
                    .getAppWidgetIds(ComponentName(context, VierWidgetProvider::class.java))
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }
    }
}
