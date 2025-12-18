package com.jlab.android.nb
import android.annotation.SuppressLint
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.util.Log
import com.jlab.android.nb.LoginActivity
import com.jlab.android.nb.utils.PreferenceUtils
import com.onesignal.OneSignal
import com.onesignal.debug.LogLevel
import com.onesignal.notifications.INotificationClickEvent
import com.onesignal.notifications.INotificationClickListener
import com.onesignal.user.state.IUserStateObserver
import com.onesignal.user.state.UserChangedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

const val ONESIGNAL_APP_ID = "11ba194b-a91d-4cac-9468-d4ad9204ff1e"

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

        // 1. observer 등록
        OneSignal.User.addObserver(object : IUserStateObserver {
            override fun onUserStateChange(state: UserChangedState) {
                val onesignalId = state.current.onesignalId
                Log.d(TAG, "User State Changed: onesignalId=$onesignalId")
                if (!onesignalId.isNullOrEmpty()) {
                    // onesignalId가 할당된 경우
                    Log.d(TAG, "Success: onesignalId received! $onesignalId")
                }
            }
        })

        // 2. observer 등록 후 바로 onesignalId 체크
        val onesignalId = OneSignal.User.onesignalId
        if (!onesignalId.isNullOrEmpty()) {
            Log.d(TAG, "onesignalId already available: $onesignalId")
        } else {
            Log.d(TAG, "onesignalId not yet available, waiting for observer...")
        }

        // Notification Click Handler
        OneSignal.Notifications.addClickListener(object : INotificationClickListener {
            override fun onClick(event: INotificationClickEvent) {
                val data = event.notification.additionalData
                Log.d(TAG, "Notification clicked with data: $data")

                PreferenceUtils.setAlarm(true)
                val intent = Intent(this@MainApplication, MainActivity::class.java)

                // 알림 제거로 뱃지 초기화
                clearNotificationBadge()
               // val intent = Intent(applicationContext, MainActivity::class.java).apply {
                //    putExtra("open_prg_push_list", openPrgPushList) // Set from notification data
               //     putExtra("pushData", data?.toString()) // Optional: Pass raw data for debugging
               //     addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
               // }
                Log.d(TAG, "Launching MainActivity with intent: $intent, extras: ${intent.extras}")
                applicationContext.startActivity(intent)
            }
        })
    }

    // 뱃지 초기화 메서드
    fun clearNotificationBadge() {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll() // 모든 알림 제거
        Log.d(TAG, "All notifications cleared to reset badge")
    }
}
