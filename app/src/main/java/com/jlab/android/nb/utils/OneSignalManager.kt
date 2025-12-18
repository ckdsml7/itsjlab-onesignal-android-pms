import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.jlab.android.nb.utils.PreferenceUtils
import com.onesignal.OneSignal
import com.onesignal.user.state.IUserStateObserver
import com.onesignal.user.state.UserChangedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class OneSignalManager(private val context: Context) {

    companion object {
        private const val ONESIGNAL_APP_ID = "11ba194b-a91d-4cac-9468-d4ad9204ff1e" // 실제 OneSignal App ID
        private const val SERVER_ENDPOINT = "os_v2_app_cg5bss5jdvgkzfdi2swzebh7d23e7ytbnhmeqcmhv3geunmm4drqphxj2yh2khforkf23kefekfus7eoh5svhm3eta2hols4zvj6eeq" // 서버 엔드포인트
        private const val TAG = "OneSignalManager"
        internal const val NOTIFICATION_PERMISSION_CODE = 100
    }

    // OneSignal 초기화 및 로그인 처리
    fun initializeAndLogin(userId: String, previousUserId: String? = null, activity: AppCompatActivity? = null) {
        // OneSignal 초기화
        //OneSignal.setLogLevel(OneSignal.LOG_LEVEL.VERBOSE, OneSignal.LOG_LEVEL.NONE)
        //OneSignal.initWithContext(context, ONESIGNAL_APP_ID)

        // 안드로이드 13 이상에서 푸시 알림 권한 요청
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activity != null) {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    activity,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    NOTIFICATION_PERMISSION_CODE
                )
            }
        }

        // UserState 변경 관찰자 등록
        val observer = object : IUserStateObserver {
            override fun onUserStateChange(state: UserChangedState) {
                GlobalScope.launch(Dispatchers.Main) {
                    try {
                        // onSignalId 및 구독 상태 가져오기
                        val pushSubscription = OneSignal.User.pushSubscription
                        val onSignalId = pushSubscription.id
                        val isSubscribed = pushSubscription.optedIn
                        val pushToken = pushSubscription.token
                        Log.d(TAG, "UserState changed - OneSignal ID: onSignalId, Subscribed: isSubscribed, Push Token: pushToken")


                        val onesignalId = OneSignal.User.onesignalId
                        if (!onesignalId.isNullOrEmpty()) {
                            Log.d(TAG, "Success: onesignalId received! $onesignalId")
                            OneSignal.login(PreferenceUtils.getUserId())
                            OneSignal.User.pushSubscription.optIn()
                        }


                        // 구독 활성화
                        if (!isSubscribed) {
                            pushSubscription.optIn()
                            Log.d(TAG, "Push subscription enabled")
                        }

                        // 푸시 토큰 확인
                        if (pushToken == null) {
                            Log.w(TAG, "Push token is null, requesting permission again")
                            OneSignal.Notifications.requestPermission(true)
                        }

                        // onSignalId가 있으면 서버로 전송
                        if (!onSignalId.isNullOrEmpty()) {
                            sendToServer(onSignalId, userId, previousUserId)
                        } else {
                            Log.e(TAG, "onSignalId is still null after UserState change")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error processing UserState change: ${e.message}")
                    }
                }
            }
        }

        // 관찰자 등록
        OneSignal.User.addObserver(observer)

        // External ID로 로그인
        GlobalScope.launch(Dispatchers.Main) {
            try {
                // 푸시 알림 권한 요청
                val permissionGranted = OneSignal.Notifications.requestPermission(true)
                Log.d(TAG, "Push permission granted: $permissionGranted")

                // External ID 설정
                OneSignal.login(userId)
                Log.d(TAG, "Logged in with External ID: $userId")
            } catch (e: Exception) {
                Log.e(TAG, "Error during login: ${e.message}")
            }
        }
    }

    // 서버로 onSignalId, userId, previousUserId 전송
    private fun sendToServer(onSignalId: String, userId: String, previousUserId: String?) {
        GlobalScope.launch(Dispatchers.IO) {
            try {
                val client = OkHttpClient()
                val json = JSONObject().apply {
                    put("onSignalId", onSignalId)
                    put("userId", userId)
                    if (previousUserId != null) {
                        put("previousUserId", previousUserId)
                    }
                }

                val requestBody = json.toString().toRequestBody("application/json".toMediaType())
                val request = Request.Builder()
                    .url(SERVER_ENDPOINT)
                    .post(requestBody)
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        Log.d(TAG, "Successfully sent to server: ${response.body?.string()}")
                    } else {
                        Log.e(TAG, "Server error: ${response.code}, ${response.body?.string()}")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error sending to server: ${e.message}")
            }
        }
    }
}
