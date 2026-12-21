package com.example

import android.app.Application
import com.example.core.network.ArianetHttpClient
import com.example.core.network.ArianetRealtimeClient
import com.example.core.notifications.RitaNotificationHelper
import com.example.core.security.EncryptedSessionStore
import com.example.data.admin.AdminRepository
import com.example.data.auth.AuthRepository
import com.example.data.calls.VoiceCallManager
import com.example.data.contacts.ContactsRepository
import com.example.data.messaging.MessagingRepository
import com.example.data.profile.ProfileRepository

class AppContainer(app: Application) {
    val sessionStore = EncryptedSessionStore(app)
    val httpClient = ArianetHttpClient(sessionStore)
    val realtimeClient = ArianetRealtimeClient(httpClient.okHttp, sessionStore)

    val authRepository = AuthRepository(httpClient, sessionStore)
    val adminRepository = AdminRepository(httpClient, sessionStore)
    val contactsRepository = ContactsRepository(app, httpClient)
    val profileRepository = ProfileRepository(app, httpClient, sessionStore)
    val messagingRepository = MessagingRepository(httpClient, realtimeClient, sessionStore)
    val voiceCallManager = VoiceCallManager(app, realtimeClient, sessionStore)
}

class RitaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        RitaNotificationHelper.createChannels(this)
        container = AppContainer(this)
    }
}
