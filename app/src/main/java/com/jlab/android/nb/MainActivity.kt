package com.jlab.android.nb

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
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
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.FileProvider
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
import androidx.core.net.toUri
import kotlinx.coroutines.withContext
import android.webkit.JavascriptInterface

class WebAppInterface(private val activity: MainActivity) {

    @JavascriptInterface
    fun triggerButtonClick(buttonName: String) {
        activity.runOnUiThread {
            when (buttonName) {
                "btnEnd2" -> activity.binding.btnEnd2.performClick()
                "btnMapping" -> activity.binding.btnMapping.performClick()
                "btnEmployment" -> activity.binding.btnEmployment.performClick()
                "btnMsg" -> activity.binding.btnMsg.performClick()
                "btnHome" -> activity.binding.btnHome.performClick()
                "btnMy" -> activity.binding.btnMy.performClick()
                "btnContract" -> activity.binding.btnContract.performClick()
                // Add more cases for other buttons as needed
                else -> Log.w("WebAppInterface", "Unknown button: $buttonName")
            }
        }
    }
}

class MainActivity : AppCompatActivity() {
    private val TAG = "MainActivity.Log"

    private val trustAllCerts = arrayOf<TrustManager>(@SuppressLint("CustomX509TrustManager")
    object : X509TrustManager {
        @SuppressLint("TrustAllX509TrustManager")
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
        @SuppressLint("TrustAllX509TrustManager")
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    })

    private val client by lazy {
        try {
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, trustAllCerts, SecureRandom())

            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
                .hostnameVerifier { _, _ -> true }
                .build()
        } catch (e: Exception) {
            Log.e(TAG, "SSL 설정 중 오류 발생", e)
            throw e
        }
    }

    internal lateinit var binding: ActivityMainBinding
    private lateinit var webView: WebView
    private var mFilePathCallback: ValueCallback<Array<Uri>>? = null
    private val FILECHOOSER_RESULTCODE = 1001

    @SuppressLint("SuspiciousIndentation")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.bottomMenu.visibility = View.GONE

        val sessionToken = PreferenceUtils.getToken()
        val id = PreferenceUtils.getUserId()
        val push = PreferenceUtils.getPush()
        val cd = PreferenceUtils.getUserCd()

        val btnMap = binding.btnMapping
        val btn_employment =binding.btnEmployment
        val btn_contract = binding.btnContract
        var btnMsg = binding.btnMsg
        var tab_my = binding.tabMy

        val userGb = PreferenceUtils.getUserGb()
        if (userGb == "6") {
            btnMsg.visibility = View.VISIBLE
            btnMap.visibility = View.VISIBLE
            btn_employment.visibility = View.GONE
            btn_contract.visibility = View.GONE

        } else {
            btnMsg.visibility = View.GONE
            btnMap.visibility = View.GONE
            btn_employment.visibility = View.VISIBLE
            btn_contract.visibility = View.VISIBLE
        }

        // WebView 초기화
        webView = binding.webView
        setupWebView()

        // 데이터 준비 (기존 코드 유지)
        val data = listOf(
            listOf("[교육기부]동물 친구들과 함께하는 올림픽 놀이", "1202300014", "서정대학교 산학협력단", "서정대학교", "대화초", "3202300101", "대화초등학교", "김배달", "화,목,", "12:00", "21:23"),
            listOf("6202500250", "michelle99", "120230001432023001012025101102000011", "0110200001", "[교육기부]동물 친구들과 함께하는 올림픽 놀이", "1202300014", "서정대학교 산학협력단", "서정대학교", "대화초", "3202300101", "대화초등학교", "김소연", "화,목,", "12:00", "21:23")
        )
        //val jsonData = JSONArray(data.map { JSONArray(it) }).toString()

        CoroutineScope(Dispatchers.Main).launch {
            // onesignalId 대기
            delay(500) // SDK 초기화 및 onesignalId 생성 대기
            val onSignalId = OneSignal.User.onesignalId
            Log.d(TAG, "(Main)onesignalId:$onSignalId, id:$id")

            if (onSignalId.isNotEmpty()) {
                OneSignal.login(id)
                delay(500) // login 완료 대기
                OneSignal.User.pushSubscription.optIn()
                delay(100) // optIn 완료 대기
                val optin = OneSignal.User.pushSubscription.optedIn
                Log.d(TAG, "onesignalId 확인 중: $onSignalId , push: $optin ")
            }

            // 초기 URL 로드
            val joinMember = intent.getBooleanExtra("joinmember", false)
            if (joinMember) {
                binding.bottomMenu.visibility = View.GONE
                webView.loadUrl(PreferenceUtils.getUrl() + "/nb/join_membership")
            } else {
                binding.bottomMenu.visibility = View.VISIBLE
                webView.loadUrl(
                    PreferenceUtils.getUrl() + "/nb/prg_student?token=$sessionToken&id=$id"
                )
            }
        }

        setButtonState(binding.btnHome)

        // 버튼 리스너 (기존 코드 유지)
        binding.btnMapping.setOnClickListener {
            setButtonState(binding.btnMapping)
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            webView.loadUrl(
                PreferenceUtils.getUrl() + "/NB/prg_mapping?token=$sessionToken&id=$id",
                headers
            )
        }

        binding.btnEmployment.setOnClickListener {
            setButtonState(binding.btnEmployment)
            val sessionToken = PreferenceUtils.getToken()
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            webView.loadUrl(
                PreferenceUtils.getUrl() + "/NB/work_list?token=$sessionToken&id=$id",
                headers
            )
        }

        binding.btnMsg.setOnClickListener {
            setButtonState(binding.btnMsg)
            val sessionToken = PreferenceUtils.getToken()
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            webView.loadUrl(
                PreferenceUtils.getUrl() + "/nb/prg_memo_list?token=$sessionToken&code=&id=$id",
                headers
            )
        }

        binding.btnHome.setOnClickListener {
            setButtonState(binding.btnHome)
            val sessionToken = PreferenceUtils.getToken()
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
                webView.loadUrl(
                    PreferenceUtils.getUrl() + "/nb/prg_student?token=$sessionToken&id=$id&cd=$cd",
                    headers
                )

             // Call clearNotificationBadge from MainApplication
            (applicationContext as MainApplication).clearNotificationBadge()    

            CoroutineScope(Dispatchers.Main).launch {
                val onSignalId = OneSignal.User.onesignalId
                if(onSignalId == ""){
                    Toast.makeText(
                        this@MainActivity,
                        "onesignal:${OneSignal.User.pushSubscription.optedIn}, ${onSignalId}, id:$id",
                        Toast.LENGTH_SHORT
                    ).show()
                    Log.d(TAG, "(Main)onesignalId:${onSignalId}, id:$id")
                    return@launch
                }
                Log.d(TAG, "push:$push , onSignalId: $onSignalId")
                if (push == "NOUSER" || push == "AndroidPush_NONALARM") {
                    OneSignal.login(id)
                    OneSignal.User.addTag("push", "1")
                    Log.d(TAG, "로그인 시도 :$id")
                    delay(500)
                    OneSignal.User.pushSubscription.optIn()
                    delay(500)

                    Toast.makeText(
                        this@MainActivity,
                        "onesignal:${OneSignal.User.pushSubscription.optedIn}, ${onSignalId}, id:$id",
                        Toast.LENGTH_SHORT
                    ).show()
                    Log.d(TAG, "(Main)onesignalId:${onSignalId}, id:$id")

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

        binding.btnMy.setOnClickListener {
            setButtonState(binding.btnMy)
            val sessionToken = PreferenceUtils.getToken()
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            webView.loadUrl(
                PreferenceUtils.getUrl() + "/nb/my_page?token=$sessionToken&code=&id=$id",
                headers
            )
        }

        binding.btnContract.setOnClickListener {
            setButtonState(binding.btnContract)
            val sessionToken = PreferenceUtils.getToken()
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            webView.loadUrl(
                PreferenceUtils.getUrl() + "/nb/contract_list?token=$sessionToken&code=&id=$id",
                headers
            )
        }

        binding.btnEnd2.setOnClickListener {
            setButtonState(binding.btnEnd2)
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    // 버튼 상태 설정 헬퍼 함수
    private fun setButtonState(selectedButton: View) {
        // 모든 버튼 비활성화
        binding.btnMapping.isSelected = false
        binding.btnEmployment.isSelected = false
        binding.btnMsg.isSelected = false
        binding.btnHome.isSelected = false
        binding.btnEnd2.isSelected = false
        binding.btnMy.isSelected = false
        binding.btnContract.isSelected = false
        // 선택된 버튼만 활성화
        selectedButton.isSelected = true
    }

    private fun proceedWithRequest(activity: Activity, userId: String, strPass: String, onSignalId: String) {
        val url = PreferenceUtils.getUrl() + "api/Token?type=0&onSignalId=$onSignalId&userid=$userId&pass=$strPass&token="
        val request = Request.Builder()
            .url(url)
            .get()
            .addHeader("Authorization", "Bearer YOUR_TOKEN")
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "GET 요청 실패", e)
                runOnUiThread {
                    Toast.makeText(activity, "GET 요청 실패: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val responseBody = response.body?.string()
                Log.d(TAG, "GET 응답: $responseBody")

                runOnUiThread {
                    if (response.isSuccessful && responseBody != null) {
                        val parts = responseBody.split(",")
                        val userNickname = parts[1].substring(0, parts[1].length)

                        if (userNickname.isEmpty()) {
                            Toast.makeText(activity, "아이디나 비밀번호가 다릅니다.(1)", Toast.LENGTH_LONG).show()
                            Log.d(TAG, "로그인 실패: 아이디나 비밀번호 불일치")
                            return@runOnUiThread
                        } else {
                            Toast.makeText(activity, "로그인 성공!", Toast.LENGTH_SHORT).show()
                            val sessionToken = parts[0].substring(0, parts[0].length)
                            val userGb = parts[2].substring(0, parts[2].length)
                            val push = parts[3].substring(0, parts[3].length)

                            PreferenceUtils.setUserId(userId)
                            PreferenceUtils.setPassword(strPass)
                            PreferenceUtils.setToken(sessionToken)
                            PreferenceUtils.setPush(push)
                            PreferenceUtils.setUserGb(userGb)

                            val intent = Intent(activity, MainActivity::class.java)
                            intent.removeExtra("joinmember")
                            activity.startActivity(intent)
                            activity.finish()
                        }
                    } else {
                        Toast.makeText(activity, "아이디와 비밀번호가 다릅니다.(2)", Toast.LENGTH_LONG).show()
                        return@runOnUiThread
                    }
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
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

        // Add the JavaScript interface
        webView.addJavascriptInterface(WebAppInterface(this), "AndroidInterface")

        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.HONEYCOMB) {
            webView.settings.displayZoomControls = false
        }

        // WebViewClient 설정
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                Log.d(TAG, "shouldOverrideUrlLoading: $url")

                // Check if the URL is for a PDF and if it's a user-initiated action
                if (url.endsWith(".pdf", ignoreCase = true) && request.isForMainFrame) {
                    // User explicitly clicked a link to download a PDF
                    //downloadAndOpenPdf(url)
                    return true
                }

                // ReportViewer.aspx to be opened in an external browser
                if (url.contains("ReportViewer.aspx")) {
                    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
                    startActivity(intent)
                    Log.d(TAG, "Opening ReportViewer in external browser: $url")
                    return true
                }

                // Other links to be opened in an external browser
                if (request.isForMainFrame && !url.startsWith(PreferenceUtils.getUrl())) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    startActivity(intent)
                    Log.d(TAG, "Opening external link: $url")
                    return true
                }

                return false
            }

            private fun shouldOverrideUrlLoading2(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                Log.d(TAG, "shouldOverrideUrlLoading: $url")

                // PDF 다운로드 및 열기
//                if (url.endsWith(".pdf", ignoreCase = true)) {
//                    downloadAndOpenPdf(url)
//                    return true
//                }

                // ReportViewer.aspx를 외부 브라우저에서 열기
                if (url.contains("ReportViewer.aspx")) {
                    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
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
                        intent.setDataAndType(url.toUri(), "application/pdf")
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
                val url = request.url.toString()
                Log.d(TAG, "Intercepting request: $url")

                // Check if the URL is for a file you want to download
                if (url.endsWith(".pdf", ignoreCase = true)) {
                    // Download the file
                    //downloadFile(url)
                    downloadAndOpenPdf(url);
                    return null // Return null to indicate that the WebView should not handle the request
                }


                return super.shouldInterceptRequest(view, request)
            }

            private fun downloadFile(url: String) {
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val fileName = url.substring(url.lastIndexOf('/') + 1)
                        val file = File(getExternalFilesDir(null), fileName)

                        Log.d(TAG, "Downloading file: $url to $file")

                        val request = Request.Builder().url(url).build()
                        val response = client.newCall(request).execute()

                        if (response.isSuccessful) {
                            response.body?.byteStream()?.use { input ->
                                FileOutputStream(file).use { output ->
                                    input.copyTo(output)
                                }
                            }

                            withContext(Dispatchers.Main) {
                                Toast.makeText(this@MainActivity, "$fileName downloaded", Toast.LENGTH_SHORT).show()
                                openPdf(file)
                            }
                            Log.d(TAG, "File downloaded successfully: $fileName")
                        } else {
                            Log.e(TAG, "Failed to download file: ${response.message}")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error downloading file", e)
                    }
                }
            }

            private fun openPdf(file: File) {
                val uri = FileProvider.getUriForFile(
                    this@MainActivity,
                    "${packageName}.fileprovider",
                    file
                )

                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                if (intent.resolveActivity(packageManager) != null) {
                    startActivity(intent)
                } else {
                    //Toast.makeText(this, "No PDF viewer found", Toast.LENGTH_SHORT).show()
                }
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

            @SuppressLint("SetJavaScriptEnabled")
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                val href = view?.hitTestResult?.extra
                if (href != null && href.contains("ReportViewer.aspx")) {
                    val intent = Intent(Intent.ACTION_VIEW, href.toUri())
                    startActivity(intent)
                    Log.d(TAG, "Popup intercepted and opened externally: $href")
                    return true
                }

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

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                mFilePathCallback?.onReceiveValue(null)
                mFilePathCallback = filePathCallback

                val intents = mutableListOf<Intent>()
                if (fileChooserParams?.isCaptureEnabled == true && fileChooserParams.acceptTypes.any { it.contains("image") }) {
                    val captureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                    if (captureIntent.resolveActivity(packageManager) != null) {
                        intents.add(captureIntent)
                    }
                }

                val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = getMimeType(fileChooserParams?.acceptTypes) ?: "*/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) // Allow multiple file selection
                }
                intents.add(contentIntent)

                val pickIntent = Intent(Intent.ACTION_PICK).apply {
                    type = getMimeType(fileChooserParams?.acceptTypes) ?: "*/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) // Allow multiple file selection
                }
                intents.add(pickIntent)

                val chooserIntent = Intent.createChooser(
                    intents.firstOrNull { it.resolveActivity(packageManager) != null } ?: contentIntent,
                    "Select File"
                ).apply {
                    if (intents.size > 1) {
                        putExtra(Intent.EXTRA_INITIAL_INTENTS, intents.drop(1).toTypedArray())
                    }
                }

                try {
                    startActivityForResult(chooserIntent, FILECHOOSER_RESULTCODE)
                    return true
                } catch (e: ActivityNotFoundException) {
                    mFilePathCallback?.onReceiveValue(null)
                    mFilePathCallback = null
                    Toast.makeText(
                        this@MainActivity,
                        "파일을 선택할 수 있는 앱이 설치되어 있지 않습니다. 파일 관리자 또는 갤러리 앱을 설치하세요.",
                        Toast.LENGTH_LONG
                    ).show()
                    return false
                }
            }

            private fun getMimeType(acceptTypes: Array<String>?): String? {
                if (acceptTypes.isNullOrEmpty()) return null
                val type = acceptTypes.firstOrNull { it.isNotEmpty() } ?: return null
                return when {
                    type.contains("image") -> "image/*"
                    type.contains("video") -> "video/*"
                    type.contains("audio") -> "audio/*"
                    type.contains("pdf") -> "application/pdf"
                    type.matches(Regex("[a-zA-Z0-9]+/[a-zA-Z0-9]+")) -> type
                    else -> "*/*"
                }
            }
        }
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    // Add onActivityResult here
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == FILECHOOSER_RESULTCODE) {
            if (mFilePathCallback == null) return
            if (resultCode == Activity.RESULT_OK) {
                val results: Array<Uri>? = data?.let {
                    if (it.clipData != null) {
                        // Multiple files selected
                        val count = it.clipData!!.itemCount
                        val uris = Array(count) { i -> it.clipData!!.getItemAt(i).uri }
                        uris
                    } else {
                        // Single file selected
                        it.data?.let { uri -> arrayOf(uri) }
                    }
                }
                mFilePathCallback?.onReceiveValue(results)
            } else {
                mFilePathCallback?.onReceiveValue(null)
            }
            mFilePathCallback = null
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 3) {
            if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                Toast.makeText(this, "모든 권한이 승인되었습니다.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "일부 권한이 거부되었습니다. 파일 업로드가 제한될 수 있습니다.", Toast.LENGTH_LONG).show()
            }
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

    private fun makePostRequest() {
        try {
            val jsonObject = JSONObject().apply {
                put("key1", "value1")
                put("key2", "value2")
            }

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = jsonObject.toString().toRequestBody(mediaType)
            val userId = "gsa201"
            val strPass = "1234"
            val onSignalId = OneSignal.User.onesignalId
            OneSignal.User.pushSubscription.optIn()

            val url = PreferenceUtils.getUrl() + "api/Token?type=0&onSignalId=$onSignalId&userid=$userId&pass=$strPass&token="

            val request = Request.Builder()
                .url(url)
                .post(requestBody)
                .addHeader("Content-Type", "application/json")
                .build()

            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    Log.e(TAG, "POST 요청 실패", e)
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            "POST 요청 실패: ${e.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val responseBody = response.body?.string()
                    Log.d(TAG, "POST 응답: $responseBody")

                    runOnUiThread {
                        if (response.isSuccessful) {
                           // Toast.makeText(this@MainActivity, "POST 요청 성공!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(
                                this@MainActivity,
                                "POST 요청 실패 - 상태 코드: ${response.code}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "POST 요청 중 예외 발생", e)
            Toast.makeText(this, "요청 중 오류 발생: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun makeGetRequest() {
        try {
            val jsonObject = JSONObject().apply {
                put("key1", "value1")
                put("key2", "value2")
            }

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = jsonObject.toString().toRequestBody(mediaType)
            val userId = "gsa201"
            val strPass = "1234"
            val onSignalId = OneSignal.User.onesignalId
            OneSignal.User.pushSubscription.optIn()
            OneSignal.User.addTag("push", "1")

            val url = PreferenceUtils.getUrl() + "api/Token?type=0&onSignalId=$onSignalId&userid=$userId&pass=$strPass&token="
            val request = Request.Builder()
                .url(url)
                .get()
                .addHeader("Authorization", "Bearer YOUR_TOKEN")
                .build()

            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    Log.e(TAG, "GET 요청 실패", e)
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            "GET 요청 실패: ${e.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val responseBody = response.body?.string()
                    Log.d(TAG, "GET 응답: $responseBody")

                    val parts: List<String> = responseBody!!.split(",")
                    val userGb = parts[2].substring(0, parts[2].length)
                    val userNickname = parts[1].substring(0, parts[1].length)
                    val sessionToken = parts[0].substring(0, parts[0].length)

                    runOnUiThread {
                        if (response.isSuccessful) {
                           //Toast.makeText(this@MainActivity, "GET 요청 성공! $sessionToken", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(
                                this@MainActivity,
                                "GET 요청 실패 - 상태 코드: ${response.code}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "GET 요청 중 예외 발생", e)
            Toast.makeText(this, "요청 중 오류 발생: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

}