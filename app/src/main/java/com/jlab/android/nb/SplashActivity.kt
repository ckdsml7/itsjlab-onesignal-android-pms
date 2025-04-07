package com.jlab.android.nb

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jlab.android.nb.databinding.ActivitySplashBinding
import com.jlab.android.nb.utils.PreferenceUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {
    private val TAG = "SplashActivity"
    private lateinit var binding: ActivitySplashBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        //setContentView(R.layout.activity_splash)

        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btHome2.animate().alpha(1f).setDuration(1000).start()

        //PublicGlobals.getInstance().setUrl("http://192.168.1.145/UniChat/");
        //PublicGlobals.getInstance().setUrl("https://192.168.1.51/Code/");
        //PublicGlobals.getInstance().setUrl("http://cnc.jlab.co.kr/UniChat/");
        //PublicGlobals.getInstance().setUrl("https://dbae.kcn.ac.kr/UniChat/");

        // PreferenceManager 초기화
         PreferenceUtils.init(this)

        val userId: String = PreferenceUtils.getUserId()
        val password: String = PreferenceUtils.getPassword()
        val sessionToken: String = PreferenceUtils.getToken().toString()

        PreferenceUtils.setConnected(false)
        // Bearer 토큰인지 확인
        if (sessionToken.split(".").size != 3) {
            PreferenceUtils.setToken("")
        }
        else {
            CoroutineScope(Dispatchers.Main).launch {
                proceedWithRequest(this@SplashActivity, userId, password, "")
                return@launch
            }
        }

        // 첫 설치 시 로그인으로
        if (PreferenceUtils.isFirstInstall()) {
            PreferenceUtils.setConnected(false)
            PreferenceUtils.setFirstInstall(false) // 첫 설치 플래그 업데이트
        }

        //Log.e("sessionToken2", sessionToken);
        if (!TextUtils.isEmpty(userId) && !TextUtils.isEmpty(password)) {
            //Log.e("login::", user.getUserId());
            // 일정 시간(예: 2초) 후에 LoginActivity로 이동
            Handler(Looper.getMainLooper()).postDelayed({
                val intent = Intent(this, LoginActivity::class.java)
                startActivity(getNextIntent())
                finish()
            }, 2000) // 2000ms = 2초

        } else {
            Handler(Looper.getMainLooper()).postDelayed({
                val intent = Intent(this, LoginActivity::class.java)
                startActivity(getNextIntent())
                finish()
            }, 2000) // 2000ms = 2초

        }
    }

    private fun getNextIntent(): Intent {
        if (PreferenceUtils.getConnected()) {
            val intent = Intent(this@SplashActivity, MainActivity::class.java)
            intent.putExtra("joinmember", false)
            return intent
        }

        return Intent(this@SplashActivity, LoginActivity::class.java)
    }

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

                        // userNickname이 빈 문자열일 경우 로그인 실패 처리
                        if (userNickname.isEmpty()) {
                            Toast.makeText(activity, "아이디나 비밀번호가 다릅니다.(1)", Toast.LENGTH_LONG).show()
                            Log.d(TAG, "로그인 실패: 아이디나 비밀번호 불일치")
                            return@runOnUiThread // 이후 작업 중단
                        }
                        else {
                            // 로그인 성공 시 처리
                            Toast.makeText(activity, "로그인 성공!", Toast.LENGTH_SHORT).show()
                            val sessionToken = parts[0].substring(0, parts[0].length)
                            //val userName = parts[1].substring(0, parts[1].length)
                            val userGb = parts[2].substring(0, parts[2].length)
                            val push = parts[3].substring(0, parts[3].length)

                            if(push == "AndroidPush_ALARM" || push == "AndroidPush_NONALARM" )
                              PreferenceUtils.setConnected(true)
                        }
                    } else {
                        Toast.makeText(activity, "아이디와 비밀번호가 다릅니다.(2)", Toast.LENGTH_LONG).show()
                        return@runOnUiThread // 이후 작업 중단
                    }
                }
            }
        })
    }
}