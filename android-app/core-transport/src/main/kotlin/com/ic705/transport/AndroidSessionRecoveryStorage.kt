package com.ic705.transport

import android.content.Context

/** Android 端把共享恢复记录保存在独立 SharedPreferences 中，App 被杀后仍可清理旧会话。 */
class AndroidSessionRecoveryStorage(context: Context) : SessionRecoveryStorage {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): String? = prefs.getString(KEY_SESSIONS, null)

    override fun write(value: String) {
        prefs.edit().putString(KEY_SESSIONS, value).commit()
    }

    private companion object {
        const val PREFS_NAME = "icom_session_recovery"
        const val KEY_SESSIONS = "sessions_v1"
    }
}
