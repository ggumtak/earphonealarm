package com.earalarm.app.ui.alarm

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.earalarm.app.appContainer
import com.earalarm.app.data.local.AlarmEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AlarmEditorViewModel(application: Application, private val state: SavedStateHandle) : AndroidViewModel(application) {
    private val scheduler = application.appContainer.scheduler
    val editing = state.getStateFlow<AlarmEntity?>("editing", null)
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saved by mutableStateOf<AlarmEntity?>(null)
        private set

    fun edit(alarm: AlarmEntity?) {
        if (saving) return
        error = null
        state["editing"] = alarm
    }

    fun save(alarm: AlarmEntity) {
        if (saving || editing.value == null) return
        saving = true
        error = null
        viewModelScope.launch {
            try {
                scheduler.save(alarm)
                state.set<AlarmEntity?>("editing", null)
                saved = alarm
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "알람을 저장하지 못했어요. 다시 시도해 주세요."
            } finally {
                saving = false
            }
        }
    }

    fun clearSavedMessage() { saved = null }
}
