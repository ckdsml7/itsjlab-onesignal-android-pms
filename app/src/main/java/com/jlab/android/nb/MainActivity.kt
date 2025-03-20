package com.jlab.android.nb

import android.content.Intent
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.util.Log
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

        // WebView 초기화
        webView = binding.webView

        setupWebView()

        // 데이터 준비
        val data = listOf(
            listOf("[교육기부]동물 친구들과 함께하는 올림픽 놀이", "1202300014", "서정대학교 산학협력단", "서정대학교", "대화초", "3202300101", "대화초등학교", "김배달", "화,목,", "12:00", "21:23"),
            listOf("6202500250", "michelle99", "120230001432023001012025101102000011", "0110200001", "[교육기부]동물 친구들과 함께하는 올림픽 놀이", "1202300014", "서정대학교 산학협력단", "서정대학교", "대화초", "3202300101", "대화초등학교", "김소연", "화,목,", "12:00", "21:23")
        )
        // JSON으로 변환
        val jsonData = JSONArray(data.map { JSONArray(it) }).toString()
        // 스타일이 포함된 HTML 콘텐츠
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
                        cell.textContent = cellData || '-'; // undefined/null일 경우 대시 표시
                        row.appendChild(cell);
                    });
                    tbody.appendChild(row);
                });
            </script>
        </body>
        </html>
    """.trimIndent()

        // 웹뷰에 로드
        //webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
        val sessionToken = PreferenceUtils.getToken()
        val id= PreferenceUtils.getUserId()

        // 초기 URL 로드
        val headers = mapOf("Authorization" to "Bearer $sessionToken")
        val joinMember = intent.getBooleanExtra("joinmember", false)  // Default to false if not found
        if (joinMember) {
            webView.loadUrl(PreferenceUtils.getUrl() + "/nb/join_membership", headers)
        } else {
            webView.loadUrl(
                PreferenceUtils.getUrl() + "/nb/prg_student?token=$sessionToken&id=$id",
                headers
            )
        }

        //Bridge를 WebView에 연결해주기
        bridge = CustomBridge(this, webView)
        webView.addJavascriptInterface(bridge!!, "MyApp");

        binding.btnLogout.setOnClickListener {
            PreferenceUtils.clear()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        //makeGetRequest();

        binding.showMenu.setOnClickListener {
            var push = PreferenceUtils.getPush()
            CoroutineScope(Dispatchers.Main).launch {
                if (push == "NOUSER") {
                    OneSignal.login(id)
                    delay(1000)
                    OneSignal.User.addTag("push", "1")
                    Log.d(TAG, "로그인 시도 :" + id)

                    var sigid = OneSignal.User.onesignalId
                    if (sigid != "") PreferenceUtils.setPush(sigid)

                } else if (push == "NONALARM") {
                    OneSignal.User.pushSubscription.optIn()
                    Log.d(TAG, "구독 활성화:" + id)
                    delay(1000)
                    if (OneSignal.User.pushSubscription.optedIn) PreferenceUtils.setPush(OneSignal.User.pushSubscription.optedIn.toString())
                }
            }

            val sessionToken = PreferenceUtils.getToken()
            val headers = mapOf("Authorization" to "Bearer $sessionToken")
            val joinMember = intent.getBooleanExtra("joinmember", false)
            if (joinMember){
                webView.loadUrl(PreferenceUtils.getUrl()+"/nb/join_membership", headers)
            }
            else {
                webView.loadUrl(
                    PreferenceUtils.getUrl() + "/nb/prg_student?token=" + sessionToken + "&id=" + id,
                    headers
                )
            }
        }

        binding.btnEnd.setOnClickListener{
            val intent = Intent(this, MainActivity::class.java)
            intent.removeExtra("joinmember")
            finishAffinity()  // 현재 태스크의 모든 액티비티 종료
            System.exit(0)    // 프로세스 완전 종료
        }
    }

    public override fun onResume() {
        super.onResume()

    }

    // WebView 설정
    private fun setupWebView() {
        //webView.webViewClient = WebViewClient() // 기본 클라이언트 설정
        //webView.webChromeClient = WebChromeClient() // 크롬 클라이언트로 추가 기능 지원
        webView.webViewClient = object : WebViewClient() {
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
        webView.webChromeClient = WebChromeClient()

        webView.settings.apply {
            javaScriptEnabled = true // 자바스크립트 활성화
            domStorageEnabled = true // DOM 스토리지 활성화
            loadWithOverviewMode = true // 화면 맞춤
            useWideViewPort = true // 뷰포트 사용
            builtInZoomControls = true // 줌 컨트롤 활성화
            displayZoomControls = false // 줌 버튼 숨김
            allowContentAccess = true   // 웹뷰를 통해 Content URL 에 접근할지 여부
            defaultTextEncodingName = "UTF-8" // 인코딩 설정
            javaScriptCanOpenWindowsAutomatically = true  // 자바스크립트가 window.open()을 사용가능
            loadWithOverviewMode = true   // 메타태그 허용
            cacheMode = WebSettings.LOAD_NO_CACHE // 캐시설정
            domStorageEnabled = true // 로컬저장소 허용
        }
        webView.settings.setSupportMultipleWindows(true)  // 새창 띄우기 허용
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.HONEYCOMB) {
            // Hide the zoom controls for HONEYCOMB+
            webView.settings.setDisplayZoomControls(false)
        }
        webView.settings.setSupportZoom(false);

        // SSL 인증서 무시 (개발용, 프로덕션에서는 적절한 인증서 사용 권장)
//        webView.webViewClient = object : WebViewClient() {
//            override fun onReceivedSslError(view: WebView?, handler: android.webkit.SslErrorHandler?, error: android.net.http.SslError?) {
//                handler?.proceed() // SSL 오류 무시
//            }
//        }

        // WebViewClient 설정
//        webView.webViewClient = object : WebViewClient() {
//            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
//                // 모든 요청에 Authorization 헤더 추가
//                val sessionToken = PreferenceUtils.getToken()
//                request.requestHeaders["Authorization"] = "$sessionToken"
//                Log.d("WebView", "Request URL: ${request.url}, Headers: ${request.requestHeaders}")
//                return null // 응답을 수정하지 않으므로 null 반환
//            }
//
//            override fun onPageFinished(view: WebView, url: String) {
//                super.onPageFinished(view, url)
//                Log.d("WebView", "Page loaded: $url")
//            }
//
//            override fun onReceivedSslError(view: WebView?, handler: android.webkit.SslErrorHandler?, error: android.net.http.SslError?) {
//                handler?.proceed() // SSL 오류 무시
//            }
//        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val sessionToken = PreferenceUtils.getToken()
                if (sessionToken.isNullOrEmpty()) {
                    Log.e("WebView", "Session Token is null or empty")
                    return null
                }
                request.requestHeaders["Authorization"] = "Bearer $sessionToken"
                Log.d("WebView", "Request URL: ${request.url}, Headers: ${request.requestHeaders}")
                return null
            }

            override fun onPageFinished(view: WebView, url: String) {
                Log.d("WebView", "Page loaded: $url")
            }

            override fun onReceivedSslError(view: WebView?, handler: android.webkit.SslErrorHandler?, error: android.net.http.SslError?) {
                Log.w("WebView", "SSL Error: $error")
                handler?.proceed() // 테스트용, 실제로는 인증서 문제 해결 필요
            }
        }

        val sessionToken = PreferenceUtils.getToken()
        if (sessionToken.isNullOrEmpty()) {
            Log.e("WebView", "Initial token is null")
            return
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

            val url = "https://192.168.1.51/Code/api/Token?type=0&onSignalId="+onSignalId+"&userid="+userId+"&pass="+ strPass + "&token="

            val request = Request.Builder()
                .url(url) // 실제 POST API 엔드포인트로 변경하세요
                .post(requestBody)
                .addHeader("Content-Type", "application/json")
                //.addHeader("Authorization", token) // 필요한 경우 토큰 추가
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
            OneSignal.User.addTag("push","1")

            val url = "https://192.168.1.51/Code/api/Token?type=0&onSignalId="+onSignalId+"&userid="+userId+"&pass="+ strPass + "&token="
            val request = Request.Builder()
                .url(url) // 실제 GET API 엔드포인트로 변경하세요
                .get()
                .addHeader("Authorization", "Bearer YOUR_TOKEN") // 필요한 경우 토큰 추가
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
                            Toast.makeText(this@MainActivity, "GET 요청 성공! " + sessionToken, Toast.LENGTH_LONG).show()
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

    // WebView 뒤로 가기 처리
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}