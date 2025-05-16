package com.jlab.android.nb

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.jlab.android.nb.databinding.ActivityLoginBinding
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
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val userId = PreferenceUtils.getUserId()
        val password = PreferenceUtils.getPassword()
        if (!TextUtils.isEmpty(userId) && !TextUtils.isEmpty(password)){
            binding.btnExit.visibility = View.VISIBLE
            binding.btnLogout.visibility = View.VISIBLE
            binding.btnRegister.visibility = View.GONE
            binding.btnLogin.visibility = View.GONE
            binding.etUserId.visibility = View.GONE
            binding.etPassword.visibility = View.GONE
        }
        else{
            binding.btnExit.visibility = View.GONE
            binding.btnLogout.visibility = View.GONE
            binding.btnRegister.visibility = View.VISIBLE
            binding.btnLogin.visibility = View.VISIBLE
            binding.etUserId.visibility = View.VISIBLE
            binding.etPassword.visibility = View.VISIBLE
        }
        binding.btnLogin.setOnClickListener {
            val email = binding.etUserId.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()

            val onSignalId = OneSignal.User.onesignalId
            CoroutineScope(Dispatchers.Main).launch {

                if (onSignalId != "") {
                    OneSignal.login(email)
                    delay(500)
                    OneSignal.User.pushSubscription.optIn()

                    Toast.makeText(
                        this@LoginActivity,
                        "onesignalId: $onSignalId, id:$email",
                        Toast.LENGTH_SHORT
                    ).show()
                    Log.d(TAG, "(Login)onesignalId:$onSignalId, id:$email")
                }
                else{
                    Log.d(TAG, "optOut!!!")
                }
            }
            if (email.isNotEmpty() && password.isNotEmpty()) {
                makeGetRequest(this@LoginActivity, email, password)
            } else {
                Toast.makeText(this, "아이디와 비밀번호를 입력하세요.", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnRegister.setOnClickListener {
            val intent = Intent(this@LoginActivity, MainActivity::class.java)
            intent.putExtra("joinmember", true)
            startActivity(intent)
        }

        binding.btnExit.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            intent.removeExtra("joinmember")
            finishAffinity()
            //System.exit(0)
        }

        binding.btnLogout.setOnClickListener {
            PreferenceUtils.setUserId("")
            PreferenceUtils.setPassword("")
            PreferenceUtils.clear()
            OneSignal.logout()
            finish()
        }
    }

    @SuppressLint("SuspiciousIndentation")
    private fun makeGetRequest(activity: Activity, userId: String, strPass: String) {
        try {
            val jsonObject = JSONObject().apply {
                put("key1", "value1")
                put("key2", "value2")
            }

            val onSignalId = OneSignal.User.onesignalId

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = jsonObject.toString().toRequestBody(mediaType)
            Toast.makeText(activity, "로그인 중... $onSignalId", Toast.LENGTH_SHORT).show()

            CoroutineScope(Dispatchers.Main).launch {

                // 권한 요청 결과 확인 (선택적)
                val permissionGranted = OneSignal.Notifications.permission
                Log.d(TAG, "푸시 권한 상태: $permissionGranted")

//                if (onSignalId.isNotEmpty()) {
//                    OneSignal.login(userId);
//                    delay(500)
//                    OneSignal.User.addTag("push", "1")
//                    delay(500)
//
//                    Log.d(TAG, "onesignalId 확인 중: $onSignalId")
//                    OneSignal.User.pushSubscription.optIn()
//                }

                proceedWithRequest(activity, userId, strPass, onSignalId)
                return@launch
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

                        if (userNickname.isEmpty()) {
                            Toast.makeText(activity, "아이디나 비밀번호가 다릅니다.(1)", Toast.LENGTH_LONG).show()
                            Log.d(TAG, "로그인 실패: 아이디나 비밀번호 불일치")
                            return@runOnUiThread
                        } else {

                            OneSignal.login(userId)

                            Toast.makeText(activity, "로그인 성공!", Toast.LENGTH_SHORT).show()
                            val sessionToken = parts[0].substring(0, parts[0].length)
                            val userGb = parts[2].substring(0, parts[2].length)
                            val push = parts[3].substring(0, parts[3].length)
                            val userCd = parts[4].substring(0, parts[4].length)

                            PreferenceUtils.setUserId(userId)
                            PreferenceUtils.setPassword(strPass)
                            PreferenceUtils.setToken(sessionToken)
                            PreferenceUtils.setPush(push)
                            PreferenceUtils.setUserGb(userGb)
                            PreferenceUtils.setUserCd(userCd)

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
}