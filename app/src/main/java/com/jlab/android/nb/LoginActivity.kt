package com.jlab.android.nb

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jlab.android.nb.databinding.ActivityLoginBinding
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
import org.json.JSONObject
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import java.util.concurrent.TimeUnit

class LoginActivity : AppCompatActivity() {
    private val TAG = "LoginActivity.Log"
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

    private lateinit var binding: ActivityLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val sigid = OneSignal.User.onesignalId
        Toast.makeText(this@LoginActivity, "onesignalId: $sigid", Toast.LENGTH_SHORT).show()

        binding.btnLogin.setOnClickListener {
            val email = binding.etUserId.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()

            CoroutineScope(Dispatchers.Main).launch {
                OneSignal.Notifications.requestPermission(true)
                val permissionGranted = OneSignal.Notifications.permission
                Log.d(TAG, "푸시 권한 상태: $permissionGranted")
                delay(500)

                OneSignal.login(email)
                delay(1000)

                val sigid = OneSignal.User.onesignalId
                OneSignal.User.addTag("push", "1")
                Log.d(TAG, "sigid: $sigid")
                delay(500)

                OneSignal.User.pushSubscription.optIn()

                Log.d(TAG, "로그인 및 푸시 구독 활성화")
            }

            if (email.isNotEmpty() && password.isNotEmpty()) {
                CoroutineScope(Dispatchers.Main).launch {
                    OneSignal.Notifications.requestPermission(true)
                    makeGetRequest(this@LoginActivity, email, password)
                }
            } else {
                Toast.makeText(this, "이메일과 비밀번호를 입력하세요.", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnRegister.setOnClickListener {
            val intent = Intent(this@LoginActivity, MainActivity::class.java)
            intent.putExtra("joinmember", true)
            startActivity(intent)
        }
    }

    private fun makeGetRequest(activity: Activity, userId: String, strPass: String) {
        try {
            val jsonObject = JSONObject().apply {
                put("key1", "value1")
                put("key2", "value2")
            }

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = jsonObject.toString().toRequestBody(mediaType)

            CoroutineScope(Dispatchers.Main).launch {
                var onSignalId: String
                var attempts = 0
                val maxAttempts = 3

                while (attempts < maxAttempts) {
                    OneSignal.login(userId)
                    delay(500)

                    Log.d(TAG, "로그인 호출: userId=$userId")
                    onSignalId = OneSignal.User.onesignalId ?: ""

                    Log.d(TAG, "onesignalId 확인 중: $onSignalId (시도: $attempts)")
                    if (onSignalId.isNotEmpty()) {
                        OneSignal.User.addTag("push", "1")
                        OneSignal.User.pushSubscription.optIn()

                        Toast.makeText(activity, "New onSignalId: $onSignalId", Toast.LENGTH_LONG).show()
                        Log.d(TAG, "onesignalId 생성 성공: $onSignalId")

                        proceedWithRequest(activity, userId, strPass, onSignalId)
                        return@launch
                    }
                    delay(500)
                    attempts++
                }

                Log.e(TAG, "onesignalId 생성 실패: 최대 시도 초과")
                //Toast.makeText(activity, "OneSignal ID가 생성되지 않았습니다.", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Log.e(TAG, "GET 요청 중 예외 발생", e)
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
                            Toast.makeText(activity, "아이디와 비밀번호가 다릅니다.", Toast.LENGTH_LONG).show()
                            Log.d(TAG, "로그인 실패: 아이디와 비밀번호 불일치")
                            return@runOnUiThread // 이후 작업 중단
                        }

                        // 로그인 성공 시 처리
                        Toast.makeText(activity, "로그인 성공!", Toast.LENGTH_SHORT).show()
                        val returnVal = parts[0].substring(0, parts[0].length)
                        val userGb = parts[2].substring(0, parts[2].length)
                        val sessionToken = parts[0].substring(0, parts[0].length)
                        val push = parts[3].substring(0, parts[3].length)

                        PreferenceUtils.setUserId(userId)
                        PreferenceUtils.setPassword(strPass)
                        PreferenceUtils.setToken(sessionToken)
                        PreferenceUtils.setPush(push)

                        val intent = Intent(activity, MainActivity::class.java)
                        intent.removeExtra("joinmember")
                        activity.startActivity(intent)
                        activity.finish()
                    } else {
                        Toast.makeText(activity, "아이디와 비밀번호가 다릅니다. ${response.code}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
    }
}