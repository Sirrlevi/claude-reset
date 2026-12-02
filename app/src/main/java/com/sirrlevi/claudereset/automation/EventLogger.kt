package com.sirrlevi.claudereset.automation

import android.content.Context
import com.sirrlevi.claudereset.data.AppDatabase
import com.sirrlevi.claudereset.data.EventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object EventLogger {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun log(context: Context, type: String, detail: String) {
        scope.launch {
            runCatching {
                AppDatabase.get(context).eventDao().insert(
                    EventEntity(type = type, detail = detail.take(500))
                )
            }
        }
    }
}
