package com.jlab.android.nb

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import androidx.appcompat.app.AppCompatActivity
import com.jlab.android.nb.utils.PreferenceUtils

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {
    private val TAG = "SplashActivity"
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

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

        //Log.e("sessionToken2", sessionToken);
        if (!TextUtils.isEmpty(userId) && !TextUtils.isEmpty(password)) {
            //Log.e("login::", user.getUserId());
            startActivity(getNextIntent())
            finish()
        } else {
            startActivity(getNextIntent())
            finish()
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