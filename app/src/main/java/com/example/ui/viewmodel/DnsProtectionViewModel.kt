package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.dns.DnsProtectionRepository
import com.example.data.model.DnsProtectionDashboard
import com.example.data.model.DnsProtectionMethod
import com.example.data.model.DnsRuleType
import com.example.data.model.KeywordMatchMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DnsProtectionViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DnsProtectionRepository.getInstance(application)

    val dashboard: StateFlow<DnsProtectionDashboard> = repository.observeDashboard()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DnsProtectionDashboard()
        )

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    fun refresh() {
        repository.triggerRefresh()
    }

    fun selectMethod(method: DnsProtectionMethod) {
        viewModelScope.launch {
            repository.selectMethod(method)
        }
    }

    fun confirmPrivateDnsSetup(confirmed: Boolean) {
        viewModelScope.launch {
            repository.confirmPrivateDnsSetup(confirmed)
            _message.value = if (confirmed) {
                "Marked as user-confirmed. WILLGUARD cannot verify the active Android resolver."
            } else {
                "Private DNS confirmation cleared."
            }
        }
    }

    fun selectVerifiedPreset(presetId: String) {
        viewModelScope.launch {
            repository.selectVerifiedPreset(presetId)
            _message.value = "Preset saved locally. Configure its hostname in Android Private DNS."
        }
    }

    fun saveCustomDnsProvider(name: String, hostname: String, onError: (String) -> Unit, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.saveCustomDnsProvider(name, hostname)
                .onSuccess {
                    _message.value = "Custom provider saved locally. Apply it manually in Android Private DNS."
                    onSaved()
                }
                .onFailure { err ->
                    onError(err.localizedMessage ?: "Invalid DNS-over-TLS hostname.")
                }
        }
    }

    fun confirmCustomDnsSetup(confirmed: Boolean) {
        viewModelScope.launch {
            repository.confirmCustomDnsSetup(confirmed)
            _message.value = if (confirmed) {
                "Custom DNS setup marked as user-confirmed."
            } else {
                "Custom DNS confirmation cleared."
            }
        }
    }

    fun updateVpnUpstream(ipv4: String, ipv6: String, onError: (String) -> Unit, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.updateVpnUpstream(ipv4, ipv6)
                .onSuccess {
                    _message.value = "Upstream resolver saved locally."
                    onSaved()
                }
                .onFailure { err ->
                    onError(err.localizedMessage ?: "Invalid upstream resolver address.")
                }
        }
    }

    fun setBuiltInCategory(adult: Boolean? = null, gambling: Boolean? = null, malware: Boolean? = null) {
        viewModelScope.launch {
            repository.setBuiltInCategory(adult = adult, gambling = gambling, malware = malware)
        }
    }

    fun addCustomDnsRule(domain: String, ruleType: DnsRuleType, note: String, onError: (String) -> Unit, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.addCustomDnsRule(domain, ruleType, note)
                .onSuccess {
                    _message.value = "Added ${ruleType.label.lowercase()} rule locally."
                    onSaved()
                }
                .onFailure { err ->
                    onError(err.localizedMessage ?: "Invalid domain name.")
                }
        }
    }

    fun toggleCustomDnsRule(id: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleCustomDnsRule(id, enabled)
        }
    }

    fun deleteCustomDnsRule(id: String) {
        viewModelScope.launch {
            repository.deleteCustomDnsRule(id)
        }
    }

    fun setKeywordShieldEnabled(enabled: Boolean, disclosureAccepted: Boolean = false) {
        viewModelScope.launch {
            repository.setKeywordShieldEnabled(enabled, disclosureAccepted)
            _message.value = if (enabled) {
                "Keyword Shield enabled locally. Make sure Accessibility Service is active."
            } else {
                "Keyword Shield turned off."
            }
        }
    }

    fun addKeywordRule(keyword: String, matchMode: KeywordMatchMode, onError: (String) -> Unit, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.addKeywordRule(keyword, matchMode)
                .onSuccess {
                    _message.value = "Keyword rule saved locally."
                    onSaved()
                }
                .onFailure { err ->
                    onError(err.localizedMessage ?: "Enter a valid keyword.")
                }
        }
    }

    fun toggleKeywordRule(id: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleKeywordRule(id, enabled)
        }
    }

    fun deleteKeywordRule(id: String) {
        viewModelScope.launch {
            repository.deleteKeywordRule(id)
        }
    }

    fun prepareVpnIntent(): Intent? = repository.prepareVpnIntent(getApplication())

    fun startLocalVpnAfterConsent() {
        viewModelScope.launch {
            repository.recordVpnConsentAccepted()
            repository.startLocalVpnService(getApplication())
                .onFailure { err ->
                    _message.value = err.localizedMessage ?: "Could not start WILLGUARD Local VPN."
                }
            repository.triggerRefresh()
        }
    }

    fun stopLocalVpn() {
        repository.stopLocalVpnService(getApplication())
        repository.triggerRefresh()
        _message.value = "WILLGUARD Local VPN stopped."
    }
}
