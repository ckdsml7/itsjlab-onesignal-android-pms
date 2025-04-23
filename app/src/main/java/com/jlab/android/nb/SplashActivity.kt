package com.jlab.android.nb

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jlab.android.nb.LoginActivity
import com.jlab.android.nb.MainActivity
import com.jlab.android.nb.databinding.ActivitySplashBinding
import com.jlab.android.nb.utils.PreferenceUtils
import com.onesignal.OneSignal
import okhttp3.*
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import java.util.concurrent.TimeUnit

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {
    private val TAG = "SplashActivity.Log"
    private lateinit var binding: ActivitySplashBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btHome2.animate().alpha(1f).setDuration(1000).start()

        // PreferenceManager 초기화
        PreferenceUtils.init(this)

        val userId = PreferenceUtils.getUserId()
        val password = PreferenceUtils.getPassword()
        val sessionToken = PreferenceUtils.getToken().toString()

        PreferenceUtils.setConnected(false)

        // 첫 설치 시 로그인 화면으로
        if (PreferenceUtils.isFirstInstall()) {
            PreferenceUtils.setFirstInstall(false)
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        // 저장된 userId와 password가 있으면 자동 로그인 시도
        if (!TextUtils.isEmpty(userId) && !TextUtils.isEmpty(password)) {
            proceedWithRequest(this, userId, password, "")
        } else {
            // 저장된 정보가 없으면 LoginActivity로 이동
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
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
                    Toast.makeText(activity, "서버 연결 실패: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                    startActivity(Intent(activity, LoginActivity::class.java))
                    finish()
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
                            Toast.makeText(activity, "아이디나 비밀번호가 다릅니다.", Toast.LENGTH_LONG).show()
                            startActivity(Intent(activity, LoginActivity::class.java))
                            finish()
                            return@runOnUiThread
                        }

                        // 로그인 성공 시 처리
                        val sessionToken = parts[0].substring(0, parts[0].length)
                        val userGb = parts[2].substring(0, parts[2].length)
                        val push = parts[3].substring(0, parts[3].length)

                        PreferenceUtils.setToken(sessionToken)
                        PreferenceUtils.setConnected(true)

                        val onSignalId = OneSignal.User.onesignalId
                        Log.d(TAG, "onSignalId: $onSignalId")

                        // MainActivity로 이동
                        val intent = Intent(activity, MainActivity::class.java)
                        //intent.putExtra("joinmember", false)
                        startActivity(intent)
                        finish()
                    } else {
                        Toast.makeText(activity, "아이디와 비밀번호가 다릅니다.", Toast.LENGTH_LONG).show()
                        startActivity(Intent(activity, LoginActivity::class.java))
                        finish()
                    }
                }
            }
        })
    }
}