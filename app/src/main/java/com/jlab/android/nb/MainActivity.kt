package com.jlab.android.nb

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.view.View
import android.webkit.JsResult
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.jlab.android.nb.LoginActivity
import com.jlab.android.nb.RegisterActivity
import com.jlab.android.nb.SplashActivity
import com.jlab.android.nb.databinding.ActivityMainBinding
import com.jlab.android.nb.utils.FileProviderSupport
import com.jlab.android.nb.utils.PreferenceUtils
import com.onesignal.OneSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class MainActivity : AppCompatActivity() {
    private val TAG = "MainActivity.Log"

//    private val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
//        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
//        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
//        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
//    })  private val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
//        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
//        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
//        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
//    })

//    private val client by lazy {
//        try {
//            val sslContext = SSLContext.getInstance("TLS")
//            sslContext.init(null, trustAllCerts, SecureRandom())
//
//            OkHttpClient.Builder()
//                .connectTimeout(30, TimeUnit.SECONDS)
//                .readTimeout(30, TimeUnit.SECONDS)
//                .writeTimeout(30, TimeUnit.SECONDS)
//                .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
//                .hostnameVerifier { _, _ -> true }
//                .build()
//        } catch (e: Exception) {
//            Log.e(TAG, "SSL 설정 중 오류 발생", e)
//            throw e
//        }
//    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var webView: WebView
    var bridge: CustomBridge? = null

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private val FILE_CHOOSER_REQUEST_CODE = 1001

    private fun handleNotificationIntent(intent: Intent?) {
        Log.e(TAG, "getAlarm:" + PreferenceUtils.getAlarm())
        if(PreferenceUtils.getAlarm() == true) {
            val sessionToken = PreferenceUtils.getToken()
            val id = PreferenceUtils.getUserId()
            Log.d(TAG, "SessionToken: $sessionToken, UserId: $id")
            if (sessionToken.isNullOrEmpty() || id.isNullOrEmpty()) {
                Log.e(TAG, "Session token or user ID is missing")
                Toast.makeText(this, "Please log in again", Toast.LENGTH_SHORT).show()
                return
            }
            PreferenceUtils.setAlarm(false)
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            webView.loadUrl(
                PreferenceUtils.getUrl() + "/nb/prg_push_list?token=$sessionToken&id=$id",
                headers
            )
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val sessionToken = PreferenceUtils.getToken()
        val id = PreferenceUtils.getUserId()
        val push = PreferenceUtils.getPush()

        val btnMap = binding.btnMap
        val btnFind = binding.btnFind

        val userGb = PreferenceUtils.getUserGb()
        if (userGb == "6") {
            btnMap.visibility = View.VISIBLE
            btnFind.visibility = View.GONE
        } else {
            btnMap.visibility = View.GONE
            btnFind.visibility = View.VISIBLE
        }

        // WebView 초기화
        webView = binding.webView
        setupWebView()

        // Handle intent from notification
        if(PreferenceUtils.getAlarm() == true)
         handleNotificationIntent(intent)
        else {

            CoroutineScope(Dispatchers.Main).launch {
                // onesignalId 대기
                delay(1000) // SDK 초기화 및 onesignalId 생성 대기
                val onSignalId = OneSignal.User.onesignalId
                Toast.makeText(
                    this@MainActivity,
                    "onesignalId: $onSignalId, id:$id",
                    Toast.LENGTH_SHORT
                ).show()
                Log.d(TAG, "(Main)onesignalId:$onSignalId, id:$id")

                //webView.loadUrl("https://192.168.1.51/Code/HtmlPage1.html") // 실제 웹사이트 URL로 변경

                // 초기 URL 로드
                val joinMember = intent.getBooleanExtra("joinmember", false)
                if (joinMember) {
                    webView.loadUrl(PreferenceUtils.getUrl() + "/nb/join_membership")
                } else {
                    webView.loadUrl(
                        PreferenceUtils.getUrl() + "/nb/prg_student?token=$sessionToken&id=$id"
                    )
                }
            }
        }

        // 버튼 리스너 (기존 코드 유지)
        binding.btnMap.setOnClickListener {
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            webView.loadUrl(
                PreferenceUtils.getUrl() + "/NB/prg_mapping?token=$sessionToken&id=$id",
                headers
            )
        }

        binding.btnFind.setOnClickListener {
            val sessionToken = PreferenceUtils.getToken()
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            webView.loadUrl(
                PreferenceUtils.getUrl() + "/NB/prg_FindJob?token=$sessionToken&id=$id",
                headers
            )
        }

        binding.btnMsg.setOnClickListener {
            if (push != "NOUSER") {
                val sessionToken = PreferenceUtils.getToken()
                val headers = mapOf("Authorization" to "Bearer $sessionToken")
                webView.loadUrl(
                    PreferenceUtils.getUrl() + "/nb/prg_memo_list?token=$sessionToken&code=&id=$id",
                    headers
                )
            }
        }

        binding.showMenu.setOnClickListener {

            val sessionToken = PreferenceUtils.getToken()
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            val joinMember = intent.getBooleanExtra("joinmember", false)
            if (joinMember) {
                webView.loadUrl(PreferenceUtils.getUrl() + "/nb/join_membership", headers)
            } else {
                webView.loadUrl(
                    PreferenceUtils.getUrl() + "/nb/prg_student?token=$sessionToken&id=$id",
                    headers
                )
            }

            CoroutineScope(Dispatchers.Main).launch {
                val onSignalId = OneSignal.User.onesignalId
                Log.d(TAG, "push:$push , onSignalId: $onSignalId")
                if (push == "NOUSER" || push == "NONALARM") {
                    OneSignal.login(id)
                    delay(500)
                    OneSignal.User.addTag("push", "1")
                    Log.d(TAG, "로그인 시도 :$id")
                    delay(500)
                    OneSignal.User.pushSubscription.optIn()
                    delay(500)

                    Toast.makeText(
                        this@MainActivity,
                        "onesignalId: $onSignalId, id:$id",
                        Toast.LENGTH_SHORT
                    ).show()
                    Log.d(TAG, "(Main)onesignalId:$onSignalId, id:$id")

                   // proceedWithRequest(this@MainActivity, id, PreferenceUtils.getPassword() , onSignalId)
                }
                else if (push != null) {
                    if (!push.contains("AndroidPush_NOALARM")) {
                        OneSignal.login(id)
                        delay(500)
                        OneSignal.User.addTag("push", "1")
                        delay(500)
                        OneSignal.User.pushSubscription.optIn()
                        Log.d(TAG, "구독 활성화:$id")

                      //  proceedWithRequest(this@MainActivity, id, PreferenceUtils.getPassword() , onSignalId)
                    }
                }
            }
        }

        binding.btnEnd.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
//            val sessionToken = PreferenceUtils.getToken()
//            val id = PreferenceUtils.getUserId()
//            val headers = mapOf("Authorization" to "Bearer $sessionToken")
//            webView.loadUrl(
//                PreferenceUtils.getUrl() + "/nb/prg_push_list?token=$sessionToken&id=$id",
//                headers
//            )
        }
    }

    override fun onResume() {
        super.onResume()

        handleNotificationIntent(intent)
    }

    // WebView 설정
    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            allowContentAccess = true
            defaultTextEncodingName = "UTF-8"
            javaScriptCanOpenWindowsAutomatically = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            setSupportMultipleWindows(true)
            setSupportZoom(false)
        }

        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.HONEYCOMB) {
            webView.settings.displayZoomControls = false
        }

        // WebViewClient 설정
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                Log.d(TAG, "shouldOverrideUrlLoading: $url")

                // PDF 다운로드 및 열기
                if (url.endsWith(".pdf", ignoreCase = true)) {
                    downloadAndOpenPdf(url)
                    return true
                }

                // ReportViewer.aspx를 외부 브라우저에서 열기
                if (url.contains("ReportViewer.aspx")) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    startActivity(intent)
                    Log.d(TAG, "Opening ReportViewer in external browser: $url")
                    return true
                }

                /* OZViewer */
                var fileName = ""
                var exportData = ""
                var isSuccess: Boolean = false
                if(
                    url.indexOf("?getSchedulerPrint=ozwebview") != -1 ||
                    url.indexOf("?getSchedulerExport=ozwebview") != -1
                ) {
                    //for, print_exportfrom=scheduler/server, use_form_method_get=true
                    try {
                        val intent = Intent()
                        intent.setAction(Intent.ACTION_VIEW)
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        intent.setDataAndType(Uri.parse(url), "application/pdf")
                        applicationContext.startActivity(intent)

                        return true
                    } catch (e: java.lang.Exception) {
                    }
                    return false
                } else {
                    val arr: Array<String> =
                        url.split(";".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()

                    if (arr.size != 3) {
                        return false
                    }

                    fileName = arr[1].replace("ozexport=".toRegex(), "")
                    exportData = arr[2]
                    if (fileName == "ozprint") {
                        fileName = fileName + ".pdf"
                    }
                    val path = getExternalFilesDir(null).toString()
                    fileName = "$path/$fileName"
                }

                val pdfAsBytes = Base64.decode(exportData.replace("base64,".toRegex(), ""), 0)
                val filePath = File(fileName)
                var os: FileOutputStream? = null
                try {
                    if (!filePath.exists()) {
                        filePath.createNewFile()
                    }

                    os = FileOutputStream(filePath, true)
                } catch (e: FileNotFoundException) {
                    e.printStackTrace()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
                try {
                    os!!.write(pdfAsBytes)
                    os.close()

                    isSuccess = true
                } catch (e: IOException) {
                    e.printStackTrace()
                }

                if (fileName.indexOf("ozprint.pdf") != -1) {
                    //예제에서는 인쇄 시, Intent로 띄우고 있지만, 상황에 맞게 수정하여 사용하면 됩니다.

                    var uri: Uri? = null
                    uri = if (Build.VERSION.SDK_INT >= 29) {
                        FileProviderSupport.getUriForFileSimpleFile(applicationContext, filePath)
                    } else {
                        Uri.fromFile(filePath)
                    }

                    val intent = Intent()
                    intent.setAction(Intent.ACTION_VIEW)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

                    intent.setDataAndType(uri, "application/pdf")
                    applicationContext.startActivity(intent)
                }

                if (isSuccess) {
                    Toast.makeText(applicationContext, "$fileName 파일이 저장되었습니다.", Toast.LENGTH_SHORT)
                        .show()
                    return true
                }


                // 기타 링크를 외부 브라우저에서 열기
                if (request.isForMainFrame && !url.startsWith(PreferenceUtils.getUrl())) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    startActivity(intent)
                    Log.d(TAG, "Opening external link: $url")
                    return true
                }

                return false
            }

            private fun downloadAndOpenPdf(pdfUrl: String) {
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val file = File(cacheDir, "temp.pdf")
                        val connection = URL(pdfUrl).openConnection()
                        connection.connect()

                        connection.getInputStream().use { input ->
                            FileOutputStream(file).use { output ->
                                input.copyTo(output)
                            }
                        }

                        val uri = FileProvider.getUriForFile(
                            this@MainActivity,
                            "${packageName}.fileprovider",
                            file
                        )

                        val intent = Intent(Intent.ACTION_VIEW)
                        intent.setDataAndType(uri, "application/pdf")
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        if (intent.resolveActivity(packageManager) != null) {
                            startActivity(intent)
                        } else {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pdfUrl)))
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pdfUrl)))
                    }
                }
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val sessionToken = PreferenceUtils.getToken()
                if (sessionToken.isNullOrEmpty()) {
                    //Log.e(TAG, "Session Token is null or empty")
                    return null
                }
                //request.requestHeaders["Authorization"] = "Bearer $sessionToken"
                //Log.d(TAG, "Request URL: ${request.url}, Headers: ${request.requestHeaders}")
                return null
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                Log.d(TAG, "Page loaded: $url")

                if(OneSignal.Notifications.permission == true && OneSignal.User.pushSubscription.optedIn == false)
                    OneSignal.User.pushSubscription.optIn()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                Log.e(TAG, "WebView error: ${error?.description}")
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                Log.w(TAG, "SSL error: $error")
                handler?.proceed()
            }
        }

        // WebChromeClient 설정
        webView.webChromeClient = object : WebChromeClient() {
            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("알림")
                    .setMessage(message)
                    .setPositiveButton("확인") { _, _ ->
                        result?.confirm()
                    }
                    .setCancelable(false)
                    .show()
                return true
            }

            //file upload
            override fun onShowFileChooser(
                view: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback

                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }

                startActivityForResult(Intent.createChooser(intent, "파일 선택"), FILE_CHOOSER_REQUEST_CODE)
                return true
            }

            @SuppressLint("SetJavaScriptEnabled")
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                val href = view?.hitTestResult?.extra
                if (href != null && href.contains("ReportViewer.aspx")) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(href))
                    startActivity(intent)
                    Log.d(TAG, "Popup intercepted and opened externally: $href")
                    return true
                }

                // 기본 팝업 처리 (필요 시)
                val newWebView = WebView(this@MainActivity)
                newWebView.settings.apply {
                    javaScriptEnabled = true
                    javaScriptCanOpenWindowsAutomatically = true
                    setSupportMultipleWindows(true)
                    domStorageEnabled = true
                }

                newWebView.webChromeClient = object : WebChromeClient() {
                    override fun onCloseWindow(window: WebView?) {
                        window?.destroy()
                    }
                }

                val transport = resultMsg?.obj as WebView.WebViewTransport
                transport.setWebView(newWebView)
                resultMsg.sendToTarget()

                return true
            }

            override fun onCloseWindow(window: WebView?) {
                window?.destroy()
            }
        }
    }

    //file upload
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            val results: Array<Uri>? = if (resultCode == Activity.RESULT_OK && data != null) {
                arrayOf(data.data!!)
            } else {
                null
            }
            filePathCallback?.onReceiveValue(results)
            filePathCallback = null
        }
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    private fun checkPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) { // 마시멜로우 버전과 같거나 이상이라면
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            ) {
                if (shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
                    Toast.makeText(this, "외부 저장소 사용을 위해 읽기/쓰기 필요", Toast.LENGTH_SHORT).show()
                }

                requestPermissions(
                    arrayOf(
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.CAMERA
                    ),
                    3
                ) //마지막 인자는 체크해야될 권한 갯수
            } else {
                Toast.makeText(this, "권한 승인되었음", Toast.LENGTH_SHORT).show()
            }
        }
    }

}