package com.cardialer.app.update

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class UpdatesViewModel @Inject constructor(private val updater: AppUpdater) : ViewModel() {
    val state: StateFlow<UpdateState> = updater.state
    val checkOnStart = MutableStateFlow(updater.checkOnStart)
    val hasToken = MutableStateFlow(updater.token.isNotBlank())
    val hasBuildToken get() = updater.hasBuildToken
    val repo get() = updater.repo
    /** Banner chiuso dall'utente per questa versione. */
    val dismissedBanner = MutableStateFlow(false)

    fun check() = updater.check()
    fun install() = updater.downloadAndInstall()

    fun setCheckOnStart(value: Boolean) {
        updater.checkOnStart = value
        checkOnStart.value = value
    }

    fun saveToken(token: String) {
        updater.token = token
        hasToken.value = updater.token.isNotBlank()
        updater.check()
    }
}
