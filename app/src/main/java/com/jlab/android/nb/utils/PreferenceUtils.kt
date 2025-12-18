package com.jlab.android.nb.utils

import android.content.Context
import android.content.SharedPreferences

object PreferenceUtils {
    private const val PREFS_NAME = "Prefs"
    private lateinit var prefs: SharedPreferences
    private const val PREFERENCE_KEY_CONNECTED = false
    private const val PREFERENCE_KEY_FIRSTINSTALL = true
    private const val PREFERENCE_KEY_USER_ID = "PREFERENCE_KEY_USER_ID"
    private const val PREFERENCE_KEY_USER_CD = "PREFERENCE_KEY_USER_CD"
    private const val PREFERENCE_KEY_USER_GB = "PREFERENCE_KEY_USER_GB"
    private const val PREFERENCE_KEY_PASSWORD = "PREFERENCE_KEY_PASSWORD"
    private const val PREFERENCE_KEY_TOKEN = "PREFERENCE_KEY_TOKEN"
    private const val PREFERENCE_KEY_URLS =  "https://192.168.3.59/Code/" //"https://192.168.1.51/Code/" "https://192.168.3.59/Code/" "https://nb.jlab.co.kr/Code/"
    private const val PREFERENCE_KEY_PUSH = "PREFERENCE_KEY_PUSH"
    private const val PREFERENCE_KEY_ALARM = "PREFERENCE_KEY_ALARM"
    private const val PREFERENCE_KEY_USER_NAME ="PREFERENCE_KEY_USER_NAME"

    // 초기화 메서드
    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // 데이터 저장 (다양한 타입 지원)
    fun put(key: String, value: Any) {
        prefs.edit().apply {
            when (value) {
                is String -> putString(key, value)
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                is Float -> putFloat(key, value)
                is Long -> putLong(key, value)
            }
        }.apply()
    }

    fun getUrl(): String {
        return prefs.getString(PREFERENCE_KEY_URLS, PREFERENCE_KEY_URLS) ?: ""
    }

    fun getApiUrl(): String {
        return prefs.getString(PREFERENCE_KEY_URLS, "https://192.168.3.59/") ?: ""
    }

    fun setFirstInstall(tf: Boolean) {
        prefs.edit()
            .putBoolean(PREFERENCE_KEY_FIRSTINSTALL.toString(),tf)
            .apply()
    }

    fun isFirstInstall(): Boolean {
        return prefs.getBoolean(PREFERENCE_KEY_FIRSTINSTALL.toString(), true)
    }


    fun getConnected(): Boolean {
        return prefs.getBoolean(PREFERENCE_KEY_CONNECTED.toString(), false)
    }

    fun setConnected(tf: Boolean) {
        prefs.edit()
            .putBoolean(PREFERENCE_KEY_CONNECTED.toString(), tf)
            .apply()
    }
    fun setUserId(userId: String) {
        prefs.edit()
            .putString(PREFERENCE_KEY_USER_ID, userId)
            .apply()
    }

    fun setUserGb(userGb: String) {
        prefs.edit()
            .putString(PREFERENCE_KEY_USER_GB, userGb)
            .apply()
    }

    fun setUserCd(userCd: String) {
        prefs.edit()
            .putString(PREFERENCE_KEY_USER_CD, userCd)
            .apply()
    }

    fun getUserCd(): String {
        return prefs.getString(PREFERENCE_KEY_USER_CD, "") ?: ""
    }

    fun getUserGb(): String {
        return prefs.getString(PREFERENCE_KEY_USER_GB, "") ?: ""
    }

    fun getUserId(): String {
        return prefs.getString(PREFERENCE_KEY_USER_ID, "") ?: ""
    }

    fun getUserName(): String {
        return prefs.getString(PREFERENCE_KEY_USER_NAME, "") ?: ""
    }

    fun setUserName(userName: String) {
        prefs.edit().putString(PREFERENCE_KEY_USER_NAME, userName).apply()
    }

    fun getPassword(): String {
        return prefs.getString(PREFERENCE_KEY_PASSWORD, "") ?: ""
    }

    fun setPassword(password: String) {
        prefs.edit()
            .putString(PREFERENCE_KEY_PASSWORD, password)
            .apply()
    }
    fun setToken(token: String?) {
        prefs.edit()
            .putString(PREFERENCE_KEY_TOKEN, token)
            .apply()
    }

    fun getToken(): String? {
        return prefs.getString(PREFERENCE_KEY_TOKEN, "")
    }

    fun setPush(push: String?) {
        prefs.edit()
            .putString(PREFERENCE_KEY_PUSH, push)
            .apply()
    }

    fun getPush(): String? {
        return prefs.getString(PREFERENCE_KEY_PUSH, "")
    }

    fun getAlarm(): Boolean {
        return prefs.getBoolean(PREFERENCE_KEY_ALARM.toString(), false)
    }

    fun setAlarm(tf: Boolean) {
        prefs.edit()
            .putBoolean(PREFERENCE_KEY_ALARM.toString(), tf)
            .apply()
    }

    // 데이터 읽기
    fun getString(key: String, defaultValue: String = ""): String {
        return prefs.getString(key, defaultValue) ?: defaultValue
    }

    fun getBoolean(key: String, defaultValue: Boolean = false): Boolean {
        return prefs.getBoolean(key, defaultValue)
    }

    fun getInt(key: String, defaultValue: Int = 0): Int {
        return prefs.getInt(key, defaultValue)
    }

    // 데이터 삭제
    fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    // 모든 데이터 초기화
    fun clear() {
        prefs.edit().clear().apply()
    }
}
