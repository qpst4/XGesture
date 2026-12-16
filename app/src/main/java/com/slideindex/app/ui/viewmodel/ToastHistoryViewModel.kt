package com.slideindex.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.slideindex.app.toast.ToastHistoryRecorder
import com.slideindex.app.toast.ToastRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class ToastHistoryViewModel @Inject constructor(
    private val recorder: ToastHistoryRecorder,
) : ViewModel() {
    val records: StateFlow<List<ToastRecord>> = recorder.records

    fun clear() = recorder.clear()
}
