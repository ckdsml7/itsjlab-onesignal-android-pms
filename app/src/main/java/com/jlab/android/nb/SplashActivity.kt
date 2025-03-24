package com.jlab.android.nb

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jlab.android.nb.databinding.ActivitySplashBinding
import com.jlab.android.nb.utils.PreferenceUtils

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

        // Bearer 토큰인지 확인
        if (sessionToken.split(".").size != 3) {
            PreferenceUtils.setToken("")
            PreferenceUtils.setConnected(false)
        }
        else PreferenceUtils.setConnected(true)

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
}