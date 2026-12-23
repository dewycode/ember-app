package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.commitment.CommitmentProtectionRepository
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.CommitmentDuration
import com.example.data.model.ProtectionPermissionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CommitmentViewModel(
    private val repository: CommitmentProtectionRepository
) : ViewModel() {

    val snapshot: StateFlow<CommitmentDashboardSnapshot> = repository.observeDashboard()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = CommitmentDashboardSnapshot()
        )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun refreshPermissions(source: String = "app_resume") {
        viewModelScope.launch {
            repository.evaluateAndRecordPermissions(source)
        }
    }

    fun recordAccessibilityDisclosureAccepted(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.recordAccessibilityDisclosureAccepted()
            onDone()
        }
    }

    fun activateCommitment(
        duration: CommitmentDuration,
        enabledPermissions: Set<ProtectionPermissionType>,
        accessibilityDisclosureAccepted: Boolean,
        onActivated: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.activateCommitment(
                    duration = duration,
                    enabledPermissions = enabledPermissions,
                    accessibilityDisclosureAccepted = accessibilityDisclosureAccepted
                )
                _statusMessage.value = "${duration.label} commitment started."
                onActivated()
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun endCommitmentEarly(onEnded: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.endCommitmentEarly()
                _statusMessage.value = "Commitment ended voluntarily."
                onEnded()
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun acknowledgeCompletion(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.acknowledgeCompletion()
            onDone()
        }
    }

    fun startNewCommitment(onReady: () -> Unit) {
        viewModelScope.launch {
            repository.resetForNewCommitment()
            onReady()
        }
    }

    fun clearMessage() {
        _statusMessage.value = null
    }
}
