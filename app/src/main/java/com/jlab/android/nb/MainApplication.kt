package com.jlab.android.nb
import android.app.Application
import android.util.Log
import com.onesignal.OneSignal
import com.onesignal.debug.LogLevel
import com.onesignal.user.state.IUserStateObserver
import com.onesignal.user.state.UserChangedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

const val ONESIGNAL_APP_ID = "9986ef5a-1b75-4b34-a04e-d155d6802953"

class MainApplication : Application() {
    private val TAG = "MainActivity.Log"
    override fun onCreate() {
        super.onCreate()
        OneSignal.Debug.logLevel = LogLevel.VERBOSE
        OneSignal.initWithContext(this, ONESIGNAL_APP_ID)

        // requestPermission will show the native Android notification permission prompt.
        // NOTE: It's recommended to use a OneSignal In-App Message to prompt instead.
        CoroutineScope(Dispatchers.IO).launch {
            OneSignal.Notifications.requestPermission(false)
        }

        // User State Observer 등록
        OneSignal.User.addObserver(object : IUserStateObserver {
            override fun onUserStateChange(state: UserChangedState) {
                val onesignalId = state.current.onesignalId
                val externalId = state.current.externalId
                Log.d(TAG,"User State Changed: onesignalId=$onesignalId, externalId=$externalId")
                if (onesignalId.isNullOrEmpty()) {
                    println("Error: onesignalId is empty!")
                } else {
                    println("Success: onesignalId received!")
                }
            }
        })
    }
}
