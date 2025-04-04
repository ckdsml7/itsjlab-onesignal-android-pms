package com.jlab.android.nb

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.webkit.JsResult
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jlab.android.nb.databinding.ActivityMainBinding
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
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.URL

class MainActivity : AppCompatActivity() {
    private val TAG = "MainActivity.Log"

    private val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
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

    private lateinit var binding: ActivityMainBinding
    private lateinit var webView: WebView
    var bridge: CustomBridge? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val sessionToken = PreferenceUtils.getToken()
        val id = PreferenceUtils.getUserId()
        val push = PreferenceUtils.getPush()

        Log.d(TAG, "onesignalId: ${OneSignal.User.onesignalId}")

        val onSignalId = OneSignal.User.onesignalId
        Toast.makeText(this@MainActivity, "onesignalId: $onSignalId", Toast.LENGTH_SHORT).show()

        CoroutineScope(Dispatchers.Main).launch {
            if (push == "NOUSER") {
                OneSignal.login(id)
                delay(1000)
                OneSignal.User.addTag("push", "1")
                Log.d(TAG, "로그인 시도 :$id")
                val sigid = OneSignal.User.onesignalId
                if (sigid != "") PreferenceUtils.setPush(sigid)
            } else if (push != null) {
                if (push.contains("AndroidPush_NONALARM")) {
                    OneSignal.login(id)
                    delay(1000)
                    OneSignal.User.addTag("push", "1")
                    OneSignal.User.pushSubscription.optIn()
                    Log.d(TAG, "구독 활성화:$id")
                }
            }
        }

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

        // 데이터 준비 (기존 코드 유지)
        val data = listOf(
            listOf("[교육기부]동물 친구들과 함께하는 올림픽 놀이", "1202300014", "서정대학교 산학협력단", "서정대학교", "대화초", "3202300101", "대화초등학교", "김배달", "화,목,", "12:00", "21:23"),
            listOf("6202500250", "michelle99", "120230001432023001012025101102000011", "0110200001", "[교육기부]동물 친구들과 함께하는 올림픽 놀이", "1202300014", "서정대학교 산학협력단", "서정대학교", "대화초", "3202300101", "대화초등학교", "김소연", "화,목,", "12:00", "21:23")
        )
        val jsonData = JSONArray(data.map { JSONArray(it) }).toString()
        val htmlContent = """
        <html>
        <head>
        </head>
        <body>
            <h1>교육 프로그램 정보</h1>
            <table>
                <thead>
                    <tr>
                        <th>프로그램명</th>
                        <th>코드1</th>
                        <th>기관</th>
                        <th>학교</th>
                        <th>담당자</th>
                        <th>요일</th>
                        <th>시작 시간</th>
                        <th>종료 시간</th>
                    </tr>
                </thead>
                <tbody id="dataTable"></tbody>
            </table>
            <script>
                const data = $jsonData;
                const tbody = document.getElementById('dataTable');
                data.forEach(item => {
                    const row = document.createElement('tr');
                    const cells = [
                        item[4] !== undefined ? item[4] : item[0], // 프로그램명
                        item[5] !== undefined ? item[5] : item[1], // 코드1
                        (item[6] !== undefined ? item[6] : item[2]) + ' (' + (item[7] !== undefined ? item[7] : item[3]) + ')', // 기관
                        item[10] !== undefined ? item[10] : item[6], // 학교
                        item[11] !== undefined ? item[11] : item[7], // 담당자
                        item[12] !== undefined ? item[12] : item[8], // 요일
                        item[13] !== undefined ? item[13] : item[9], // 시작 시간
                        item[14] !== undefined ? item[14] : item[10] // 종료 시간
                    ];
                    cells.forEach(cellData => {
                        const cell = document.createElement('td');
                        cell.textContent = cellData || '-';
                        row.appendChild(cell);
                    });
                    tbody.appendChild(row);
                });
            </script>
        </body>
        </html>
    """.trimIndent()

        // 초기 URL 로드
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

        // 버튼 리스너 (기존 코드 유지)
        binding.btnMap.setOnClickListener {
            val sessionToken = PreferenceUtils.getToken()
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
        }

        binding.btnEnd.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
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
                    Log.e(TAG, "Session Token is null or empty")
                    return null
                }
                //request.requestHeaders["Authorization"] = "Bearer $sessionToken"
                //Log.d(TAG, "Request URL: ${request.url}, Headers: ${request.requestHeaders}")
                return null
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                Log.d(TAG, "Page loaded: $url")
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

        val sessionToken = PreferenceUtils.getToken()
        if (sessionToken.isNullOrEmpty()) {
            Log.e(TAG, "Initial token is null")
            return
        }
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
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
                            Toast.makeText(this@MainActivity, "POST 요청 성공!", Toast.LENGTH_SHORT).show()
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
                            Toast.makeText(this@MainActivity, "GET 요청 성공! $sessionToken", Toast.LENGTH_LONG).show()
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