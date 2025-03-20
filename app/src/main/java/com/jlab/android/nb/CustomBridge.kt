package com.jlab.android.nb

import androidx.appcompat.app.AppCompatActivity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.jlab.android.nb.utils.PreferenceUtils

class CustomBridge(
    private val mContext: Context,
    private val mWebView: WebView
) : AppCompatActivity() {

    private val mHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun callChannel(channelUrl: String) {
        Log.d("channelUrl", channelUrl)
        mHandler.post {
            try {
                mWebView.loadUrl(channelUrl)
            } catch (e: Exception) {
                Log.d("callChannel", "callChannel fail")
                mWebView.loadUrl("")
            }
        }
    }

    fun disconnectWeb() {
        mHandler.post {
            try {
                mWebView.loadUrl("javascript:Disconnect()")
            } catch (e: Exception) {
                Log.d("disconnectWeb", "disconnectWeb fail")
                mWebView.loadUrl("")
            }
        }
    }

    fun startSendbird(extraChannelUrl: String) {
        val sessionToken = PreferenceUtils.getToken()
        mHandler.post {
            try {
                mWebView.loadUrl(
                    "javascript:startSendBird('" +
                            PreferenceUtils.getUserId() + "','" +
                            //PreferenceUtils.getNickname() + "','" +
                            sessionToken + "');"
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}