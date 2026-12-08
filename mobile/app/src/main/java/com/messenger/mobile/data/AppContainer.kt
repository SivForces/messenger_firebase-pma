package com.messenger.mobile.data

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.messenger.mobile.MessengerApp

class AppContainer(context: Context) {
    val sessionStore = SessionStore(context)
    val settingsStore = SettingsStore(context)
    val repo = FirebaseRepository()
}

fun CreationExtras.container(): AppContainer =
    (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MessengerApp).container