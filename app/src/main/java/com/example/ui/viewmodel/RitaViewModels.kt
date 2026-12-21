package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.network.ApiResult
import com.example.core.phone.CountryCode
import com.example.core.phone.CountryCodes
import com.example.core.phone.PhoneNormalizer
import com.example.core.security.StoredSession
import com.example.data.calls.ActiveCallUi
import com.example.data.model.AdminAuditLog
import com.example.data.model.AdminStats
import com.example.data.model.AdminUserRow
import com.example.data.model.Announcement
import com.example.data.model.BlockedUser
import com.example.data.model.CallRecord
import com.example.data.model.ChatMessage
import com.example.data.model.ConversationSummary
import com.example.data.model.DiscoveredContact
import com.example.data.model.MessageStatus
import com.example.data.model.PrivacySettings
import com.example.data.model.ReportReason
import com.example.data.model.RitaNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserReport
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val session: StoredSession? = null,
    val backendReachable: Boolean? = null,
    val backendStatusText: String = "",
    val selectedCountry: CountryCode = CountryCodes.default,
    val phoneInput: String = "",
    val phoneExample: String = PhoneNormalizer.getExampleMobilePlaceholder(CountryCodes.default),
    val phoneValidationError: String? = null,
    val otpPurpose: String = "register",
    val pendingCountry: CountryCode = CountryCodes.default,
    val pendingPhoneE164: String = "",
    val otpCodeInput: String = "",
    val otpSecondsRemaining: Int = 0,
    val knownAdminPhone: String = com.example.core.config.RitaConfig.MAIN_ADMIN_PHONE_DISPLAY,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

class AuthViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(
        AuthUiState(
            session = container.authRepository.getRestoredSession(),
            knownAdminPhone = container.sessionStore.getKnownAdminPhone()
        )
    )
    val state: StateFlow<AuthUiState> = _state.asStateFlow()
    private var countdownJob: Job? = null

    init {
        checkBackend()
    }

    fun checkBackend() {
        viewModelScope.launch {
            when (val res = container.authRepository.checkBackendConnection()) {
                is ApiResult.Success -> _state.update {
                    it.copy(backendReachable = true, backendStatusText = "متصل به Arianet BaaS")
                }
                is ApiResult.Error -> _state.update {
                    it.copy(backendReachable = false, backendStatusText = res.messageFa)
                }
            }
        }
    }

    fun restoreSessionOnLaunch(
        onRoute: (hasSession: Boolean, isAdmin: Boolean, needsUsernameSetup: Boolean, needsProfileSetup: Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val local = container.authRepository.getRestoredSession()
            if (local == null) {
                _state.update { it.copy(session = null) }
                onRoute(false, false, false, false)
                return@launch
            }
            when (val res = container.authRepository.refreshSessionIfNeeded()) {
                is ApiResult.Success -> {
                    val s = res.data
                    _state.update { it.copy(session = s) }
                    val isAdmin = s.role == "main_admin"
                    val needsUsername = !isAdmin && s.username.isBlank()
                    val needsProfile = !isAdmin && !needsUsername && !s.profileCompleted
                    onRoute(true, isAdmin, needsUsername, needsProfile)
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(session = null, errorMessage = null) }
                    onRoute(false, false, false, false)
                }
            }
        }
    }

    fun selectCountry(country: CountryCode) {
        _state.update { current ->
            val formatted = PhoneNormalizer.formatNationalInput(country, current.phoneInput)
            val validationError = if (formatted.isBlank()) {
                null
            } else {
                PhoneNormalizer.validateForCountry(country, formatted).errorMessageFa
            }
            current.copy(
                selectedCountry = country,
                phoneExample = PhoneNormalizer.getExampleMobilePlaceholder(country),
                phoneInput = formatted,
                phoneValidationError = validationError,
                errorMessage = null
            )
        }
    }

    fun updatePhone(value: String) {
        _state.update { current ->
            val formatted = PhoneNormalizer.formatNationalInput(current.selectedCountry, value)
            val validationError = if (formatted.isBlank()) {
                null
            } else {
                val res = PhoneNormalizer.validateForCountry(current.selectedCountry, formatted)
                if (res.isValid) null else null // Only show hard format error on submit to avoid noise while typing
            }
            current.copy(
                phoneInput = formatted,
                phoneValidationError = validationError,
                errorMessage = null
            )
        }
    }

    fun updateOtpCode(value: String) {
        val digits = PhoneNormalizer.toLatinDigits(value).filter { it.isDigit() }.take(6)
        _state.update { it.copy(otpCodeInput = digits, errorMessage = null) }
    }

    fun clearMessages() {
        _state.update { it.copy(errorMessage = null, infoMessage = null, phoneValidationError = null) }
    }

    /**
     * Routes the existing administrator identifier (default: 09107677699 / +989107677699) directly to
     * the password input screen instead of SMS OTP or first-time password creation.
     * Actual password verification and admin privilege checks happen strictly server-side via
     * Arianet's existing `/auth/v1/token?grant_type=password` and `/rest/v1/rpc/is_active_admin`.
     */
    fun submitPhoneOrCheckAdmin(
        purpose: String,
        onOtpSent: () -> Unit,
        onAdminSetupRequired: () -> Unit,
        onAdminLoginRequired: () -> Unit
    ) {
        val current = _state.value
        val activeAdminPhone = container.sessionStore.getKnownAdminPhone()
        if (PhoneNormalizer.isAdminPhone(current.phoneInput, activeAdminPhone)) {
            _state.update {
                it.copy(
                    isLoading = false,
                    knownAdminPhone = activeAdminPhone,
                    errorMessage = null,
                    phoneValidationError = null,
                    infoMessage = null
                )
            }
            onAdminLoginRequired()
            return
        }
        requestOtp(purpose, onOtpSent)
    }

    fun requestOtp(purpose: String, onSuccess: () -> Unit) {
        val current = _state.value
        val validation = PhoneNormalizer.validateForCountry(current.selectedCountry, current.phoneInput)
        if (!validation.isValid || validation.e164 == null) {
            _state.update {
                it.copy(phoneValidationError = validation.errorMessageFa ?: "لطفاً شماره تلفن معتبر وارد کنید.")
            }
            return
        }
        val e164 = validation.e164
        if (PhoneNormalizer.isAdminPhone(e164, container.sessionStore.getKnownAdminPhone())) {
            _state.update {
                it.copy(errorMessage = "این شماره به حساب مدیریت اختصاص دارد و ورود با پیامک OTP مجاز نیست.")
            }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    phoneValidationError = null,
                    infoMessage = null,
                    otpPurpose = purpose
                )
            }
            when (val res = container.authRepository.requestPhoneOtp(e164, purpose)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            pendingCountry = current.selectedCountry,
                            pendingPhoneE164 = e164,
                            otpCodeInput = "",
                            infoMessage = res.data.messageFa
                        )
                    }
                    startCountdown(res.data.resendAfterSeconds)
                    onSuccess()
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(isLoading = false, errorMessage = res.messageFa) }
                }
            }
        }
    }

    fun verifyOtp(onAuthenticated: (StoredSession) -> Unit) {
        val current = _state.value
        if (current.pendingPhoneE164.isBlank()) {
            _state.update { it.copy(errorMessage = "ابتدا کد تأیید را درخواست کنید.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            when (
                val res = container.authRepository.verifyPhoneOtp(
                    phoneE164 = current.pendingPhoneE164,
                    code = current.otpCodeInput
                )
            ) {
                is ApiResult.Success -> {
                    countdownJob?.cancel()
                    _state.update { it.copy(isLoading = false, session = res.data, otpCodeInput = "") }
                    onAuthenticated(res.data)
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(isLoading = false, errorMessage = res.messageFa) }
                }
            }
        }
    }

    fun setupAdminInitialPassword(
        newPassword: String,
        confirmPassword: String,
        onAdminAuthenticated: () -> Unit,
        onAlreadyInitialized: () -> Unit
    ) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            when (
                val res = container.adminRepository.setupInitialPassword(
                    rawPhone = container.sessionStore.getKnownAdminPhone(),
                    newPassword = newPassword,
                    confirmPassword = confirmPassword
                )
            ) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            session = res.data,
                            knownAdminPhone = container.sessionStore.getKnownAdminPhone(),
                            errorMessage = null
                        )
                    }
                    onAdminAuthenticated()
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(isLoading = false, errorMessage = res.messageFa) }
                    if (res.errorCode == "already_initialized") {
                        onAlreadyInitialized()
                    }
                }
            }
        }
    }

    fun loginAdmin(
        phone: String,
        password: String,
        onAdminAuthenticated: () -> Unit
    ) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            when (val res = container.adminRepository.loginAdmin(phone, password)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            session = res.data,
                            knownAdminPhone = container.sessionStore.getKnownAdminPhone(),
                            errorMessage = null
                        )
                    }
                    onAdminAuthenticated()
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(isLoading = false, errorMessage = res.messageFa) }
                }
            }
        }
    }

    fun syncKnownAdminPhone() {
        _state.update { it.copy(knownAdminPhone = container.sessionStore.getKnownAdminPhone()) }
    }

    fun claimUsername(
        rawUsername: String,
        onSaved: (StoredSession) -> Unit
    ) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            when (val res = container.profileRepository.claimUniqueUsername(rawUsername)) {
                is ApiResult.Success -> {
                    val updatedProfile = res.data
                    val updatedSession = container.sessionStore.getSession()
                        ?: _state.value.session?.copy(
                            username = updatedProfile.username,
                            displayName = updatedProfile.displayName,
                            profileCompleted = true
                        )
                    _state.update { it.copy(isLoading = false, session = updatedSession, errorMessage = null) }
                    if (updatedSession != null) {
                        onSaved(updatedSession)
                    }
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(isLoading = false, errorMessage = res.messageFa) }
                }
            }
        }
    }

    fun syncSessionProfile(profile: UserProfile) {
        _state.update { cur ->
            val s = cur.session ?: return@update cur
            cur.copy(
                session = s.copy(
                    displayName = profile.displayName,
                    username = profile.username.ifBlank { s.username },
                    avatarUrl = profile.avatarUrl,
                    profileCompleted = profile.isProfileComplete
                )
            )
        }
    }

    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
            countdownJob?.cancel()
            container.realtimeClient.disconnect()
            container.authRepository.logout()
            _state.update {
                AuthUiState(
                    backendReachable = it.backendReachable,
                    backendStatusText = it.backendStatusText
                )
            }
            onDone()
        }
    }

    private fun startCountdown(seconds: Int) {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining >= 0) {
                _state.update { it.copy(otpSecondsRemaining = remaining) }
                delay(1000)
                remaining--
            }
        }
    }
}

data class HomeUiState(
    val profile: UserProfile? = null,
    val profileCompleted: Boolean = false,
    val avatarUploadFailed: Boolean = false,
    val conversations: List<ConversationSummary> = emptyList(),
    val contacts: List<DiscoveredContact> = emptyList(),
    val callHistory: List<CallRecord> = emptyList(),
    val notifications: List<RitaNotification> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val privacySettings: PrivacySettings = PrivacySettings(),
    val blockedUsers: List<BlockedUser> = emptyList(),
    val exactSearchResult: UserProfile? = null,
    val exactSearchPerformed: Boolean = false,
    val isLoading: Boolean = false,
    val isSyncingContacts: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val activeCall: StateFlow<ActiveCallUi> = container.voiceCallManager.activeCall

    fun resetState() {
        _state.value = HomeUiState()
    }

    fun clearAvatarFailure() {
        _state.update { it.copy(avatarUploadFailed = false, errorMessage = null) }
    }

    fun loadDashboard() {
        val session = container.sessionStore.getSession() ?: return
        _state.update {
            val sameUser = it.profile?.userId == session.userId
            it.copy(
                isLoading = true,
                errorMessage = null,
                profileCompleted = session.profileCompleted,
                profile = if (sameUser) it.profile else UserProfile(
                    userId = session.userId,
                    displayName = session.displayName,
                    avatarUrl = session.avatarUrl,
                    phoneE164 = session.phoneE164,
                    isProfileComplete = session.profileCompleted
                )
            )
        }
        viewModelScope.launch {
            when (val p = container.profileRepository.fetchMyProfile()) {
                is ApiResult.Success -> _state.update {
                    it.copy(profile = p.data, profileCompleted = p.data.isProfileComplete)
                }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = p.messageFa) }
            }
            when (val c = container.messagingRepository.fetchConversations()) {
                is ApiResult.Success -> _state.update { it.copy(conversations = c.data) }
                is ApiResult.Error -> Unit
            }
            when (val calls = container.messagingRepository.fetchCallHistory()) {
                is ApiResult.Success -> _state.update { it.copy(callHistory = calls.data) }
                is ApiResult.Error -> Unit
            }
            when (val n = container.messagingRepository.fetchNotifications()) {
                is ApiResult.Success -> _state.update { it.copy(notifications = n.data) }
                is ApiResult.Error -> Unit
            }
            when (val a = container.messagingRepository.fetchAnnouncements()) {
                is ApiResult.Success -> _state.update { it.copy(announcements = a.data) }
                is ApiResult.Error -> Unit
            }
            when (val pref = container.profileRepository.fetchPrivacySettings()) {
                is ApiResult.Success -> _state.update { it.copy(privacySettings = pref.data) }
                is ApiResult.Error -> Unit
            }
            _state.update { it.copy(isLoading = false) }
        }
    }

    fun syncContacts(defaultRegionIso: String = "IR") {
        viewModelScope.launch {
            _state.update { it.copy(isSyncingContacts = true, errorMessage = null, statusMessage = null) }
            when (val res = container.contactsRepository.syncMatchedContacts(defaultRegionIso)) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        isSyncingContacts = false,
                        contacts = res.data,
                        statusMessage = if (res.data.isEmpty()) {
                            "هیچ مخاطب ثبت‌شده‌ای با شماره‌های ذخیره‌شده شما مطابقت نداشت."
                        } else {
                            "${PhoneNormalizer.toPersianDigits(res.data.size.toString())} مخاطب همگام‌سازی شد."
                        }
                    )
                }
                is ApiResult.Error -> _state.update {
                    it.copy(isSyncingContacts = false, errorMessage = res.messageFa)
                }
            }
        }
    }

    fun searchExactPhone(country: CountryCode, rawPhone: String) {
        val validation = PhoneNormalizer.validateForCountry(country, rawPhone)
        if (!validation.isValid || validation.e164 == null) {
            _state.update {
                it.copy(errorMessage = validation.errorMessageFa ?: "شماره بین‌المللی معتبر وارد کنید.")
            }
            return
        }
        val e164 = validation.e164
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, exactSearchPerformed = false) }
            when (val res = container.contactsRepository.searchByExactPhone(e164)) {
                is ApiResult.Success -> _state.update {
                    it.copy(isLoading = false, exactSearchResult = res.data, exactSearchPerformed = true)
                }
                is ApiResult.Error -> _state.update {
                    it.copy(isLoading = false, errorMessage = res.messageFa, exactSearchPerformed = true)
                }
            }
        }
    }

    fun saveProfile(
        displayName: String,
        bio: String,
        selectedImageUri: Uri?,
        removeExistingAvatar: Boolean = false,
        skipPhotoOnUploadFailure: Boolean = false,
        onDone: (UserProfile) -> Unit
    ) {
        val trimmedName = displayName.trim()
        if (trimmedName.length < 2) {
            _state.update { it.copy(errorMessage = "نام نمایشی الزامی است و باید حداقل ۲ کاراکتر باشد.") }
            return
        }
        if (trimmedName.length > 50) {
            _state.update { it.copy(errorMessage = "نام نمایشی نمی‌تواند بیشتر از ۵۰ کاراکتر باشد.") }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(isLoading = true, errorMessage = null, statusMessage = null, avatarUploadFailed = false)
            }
            var uploadedUrl: String? = null
            if (selectedImageUri != null && !skipPhotoOnUploadFailure && !removeExistingAvatar) {
                when (val upload = container.profileRepository.uploadAvatar(selectedImageUri)) {
                    is ApiResult.Success -> uploadedUrl = upload.data
                    is ApiResult.Error -> {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                avatarUploadFailed = true,
                                errorMessage = upload.messageFa
                            )
                        }
                        return@launch
                    }
                }
            }
            when (
                val res = container.profileRepository.saveProfileAndCompleteSetup(
                    displayName = trimmedName,
                    bio = bio,
                    avatarUrl = uploadedUrl,
                    removeAvatar = removeExistingAvatar
                )
            ) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            profile = res.data,
                            profileCompleted = true,
                            avatarUploadFailed = false,
                            statusMessage = "پروفایل با موفقیت ذخیره شد."
                        )
                    }
                    onDone(res.data)
                }
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, errorMessage = res.messageFa) }
            }
        }
    }

    fun updatePrivacy(settings: PrivacySettings) {
        _state.update { it.copy(privacySettings = settings) }
        viewModelScope.launch {
            when (val res = container.profileRepository.savePrivacySettings(settings)) {
                is ApiResult.Success -> _state.update { it.copy(statusMessage = "تنظیمات حریم خصوصی ذخیره شد.") }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = res.messageFa) }
            }
        }
    }

    fun loadBlockedUsers() {
        viewModelScope.launch {
            when (val res = container.profileRepository.fetchBlockedUsers()) {
                is ApiResult.Success -> _state.update { it.copy(blockedUsers = res.data) }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = res.messageFa) }
            }
        }
    }

    fun blockUser(targetUserId: String) {
        viewModelScope.launch {
            when (val res = container.profileRepository.blockUser(targetUserId)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(statusMessage = "کاربر با موفقیت مسدود شد.") }
                    loadBlockedUsers()
                }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = res.messageFa) }
            }
        }
    }

    fun unblockUser(targetUserId: String) {
        viewModelScope.launch {
            when (val res = container.profileRepository.unblockUser(targetUserId)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(statusMessage = "مسدودی کاربر برداشته شد.") }
                    loadBlockedUsers()
                }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = res.messageFa) }
            }
        }
    }

    fun submitReport(reportedUserId: String, reason: ReportReason, details: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = container.messagingRepository.submitReport(reportedUserId, reason, details)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(isLoading = false, statusMessage = "گزارش شما با موفقیت ثبت شد.") }
                    onDone()
                }
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, errorMessage = res.messageFa) }
            }
        }
    }

    fun requestAccountDeletion(onDone: () -> Unit) {
        viewModelScope.launch {
            when (val res = container.profileRepository.requestAccountDeletion()) {
                is ApiResult.Success -> {
                    _state.update { it.copy(statusMessage = "درخواست حذف حساب ثبت شد.") }
                    onDone()
                }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = res.messageFa) }
            }
        }
    }

    // Voice Call delegation
    fun startCall(peerUserId: String, peerName: String) {
        container.voiceCallManager.startOutgoingCall(peerUserId, peerName)
    }

    fun acceptCall() = container.voiceCallManager.acceptIncomingCall()
    fun rejectCall() = container.voiceCallManager.rejectIncomingCall()
    fun endCall() = container.voiceCallManager.endCall()
    fun toggleMute() = container.voiceCallManager.toggleMute()
    fun toggleSpeaker() = container.voiceCallManager.toggleSpeaker()
    fun resetCall() = container.voiceCallManager.resetCallState()

    fun clearNotices() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}

data class ChatUiState(
    val conversationId: String = "",
    val peerName: String = "",
    val peerUserId: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val isLoading: Boolean = false,
    val isSending: Boolean = false,
    val errorMessage: String? = null
)

class ChatViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()
    private var realtimeJob: Job? = null

    val currentUserId: String get() = container.sessionStore.getSession()?.userId.orEmpty()

    fun openConversation(conversationId: String, peerUserId: String, peerName: String) {
        _state.value = ChatUiState(
            conversationId = conversationId,
            peerUserId = peerUserId,
            peerName = peerName,
            isLoading = true
        )
        container.messagingRepository.subscribeToConversation(conversationId)
        realtimeJob?.cancel()
        realtimeJob = viewModelScope.launch {
            container.realtimeClient.events.collect { evt ->
                if (evt.event == "new_message" && evt.payload.optString("conversation_id") == conversationId) {
                    val incoming = ChatMessage(
                        id = evt.payload.optString("id"),
                        conversationId = conversationId,
                        senderId = evt.payload.optString("sender_id"),
                        body = evt.payload.optString("body"),
                        status = MessageStatus.DELIVERED,
                        createdAt = evt.payload.optString("created_at")
                    )
                    _state.update { s ->
                        if (s.messages.any { it.id == incoming.id }) s
                        else s.copy(messages = s.messages + incoming)
                    }
                }
            }
        }
        viewModelScope.launch {
            when (val res = container.messagingRepository.fetchMessages(conversationId)) {
                is ApiResult.Success -> _state.update { it.copy(isLoading = false, messages = res.data) }
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, errorMessage = res.messageFa) }
            }
        }
    }

    fun updateInput(value: String) {
        _state.update { it.copy(inputText = value, errorMessage = null) }
    }

    fun sendMessage() {
        val current = _state.value
        val text = current.inputText.trim()
        if (text.isEmpty() || current.isSending) return
        viewModelScope.launch {
            _state.update { it.copy(isSending = true, errorMessage = null) }
            when (val res = container.messagingRepository.sendMessage(current.conversationId, text)) {
                is ApiResult.Success -> _state.update {
                    it.copy(isSending = false, inputText = "", messages = it.messages + res.data)
                }
                is ApiResult.Error -> _state.update { it.copy(isSending = false, errorMessage = res.messageFa) }
            }
        }
    }
}

data class AdminDashboardState(
    val currentAdminPhone: String = com.example.core.config.RitaConfig.MAIN_ADMIN_PHONE_DISPLAY,
    val canShowAdminButton: Boolean = false,
    val isVerifyingAccess: Boolean = false,
    val accessVerified: Boolean = false,
    val phoneChangeOtpSent: Boolean = false,
    val pendingNewAdminPhone: String = "",
    val stats: AdminStats = AdminStats(),
    val users: List<AdminUserRow> = emptyList(),
    val reports: List<UserReport> = emptyList(),
    val auditLogs: List<AdminAuditLog> = emptyList(),
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class AdminViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(
        AdminDashboardState(currentAdminPhone = container.sessionStore.getKnownAdminPhone())
    )
    val state: StateFlow<AdminDashboardState> = _state.asStateFlow()

    fun isAdminSession(): Boolean {
        val session = container.sessionStore.getSession() ?: return false
        return session.role == "main_admin" &&
            PhoneNormalizer.isAdminPhone(session.phoneE164, container.sessionStore.getKnownAdminPhone())
    }

    /**
     * Re-verifies admin access against the live Arianet backend before showing the
     * «پنل مدیریت» button on the main screen. Regular users never see the button.
     */
    fun refreshAdminAccessForHome() {
        val session = container.sessionStore.getSession()
        if (session == null ||
            !PhoneNormalizer.isAdminPhone(session.phoneE164, container.sessionStore.getKnownAdminPhone())
        ) {
            _state.update { it.copy(canShowAdminButton = false, accessVerified = false) }
            return
        }
        viewModelScope.launch {
            when (val res = container.adminRepository.verifyActiveAdminAccess()) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            canShowAdminButton = res.data,
                            accessVerified = res.data,
                            currentAdminPhone = container.sessionStore.getKnownAdminPhone()
                        )
                    }
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(canShowAdminButton = false, accessVerified = false) }
                }
            }
        }
    }

    /**
     * Strict backend route guard invoked whenever ADMIN_DASHBOARD or ADMIN_PASSWORD is entered.
     * Denies access if the backend does not confirm active administrator privileges.
     */
    fun verifyAccessForAdminRoute(
        onAllowed: () -> Unit = {},
        onDenied: (isAuthenticated: Boolean) -> Unit
    ) {
        val session = container.sessionStore.getSession()
        if (session == null) {
            _state.update {
                it.copy(canShowAdminButton = false, accessVerified = false, isVerifyingAccess = false)
            }
            onDenied(false)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isVerifyingAccess = true, errorMessage = null) }
            when (val res = container.adminRepository.verifyActiveAdminAccess()) {
                is ApiResult.Success -> {
                    if (res.data) {
                        _state.update {
                            it.copy(
                                isVerifyingAccess = false,
                                accessVerified = true,
                                canShowAdminButton = true,
                                currentAdminPhone = container.sessionStore.getKnownAdminPhone()
                            )
                        }
                        onAllowed()
                    } else {
                        _state.update {
                            it.copy(
                                isVerifyingAccess = false,
                                accessVerified = false,
                                canShowAdminButton = false,
                                errorMessage = "شما مجوز دسترسی به پنل مدیریت را ندارید."
                            )
                        }
                        onDenied(true)
                    }
                }
                is ApiResult.Error -> {
                    _state.update {
                        it.copy(
                            isVerifyingAccess = false,
                            accessVerified = false,
                            canShowAdminButton = false,
                            errorMessage = res.messageFa
                        )
                    }
                    onDenied(true)
                }
            }
        }
    }

    fun clearAdminAccess() {
        _state.update {
            AdminDashboardState(currentAdminPhone = container.sessionStore.getKnownAdminPhone())
        }
    }

    fun loadAll() {
        if (!isAdminSession() || !_state.value.accessVerified) {
            _state.update { it.copy(errorMessage = "شما مجوز دسترسی به پنل مدیریت را ندارید.") }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    currentAdminPhone = container.sessionStore.getKnownAdminPhone()
                )
            }
            when (val info = container.adminRepository.getAdminInfo()) {
                is ApiResult.Success -> _state.update { it.copy(currentAdminPhone = info.data) }
                is ApiResult.Error -> Unit
            }
            when (val st = container.adminRepository.fetchStats()) {
                is ApiResult.Success -> _state.update { it.copy(stats = st.data) }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = st.messageFa) }
            }
            when (val u = container.adminRepository.listUsers()) {
                is ApiResult.Success -> _state.update { it.copy(users = u.data) }
                is ApiResult.Error -> Unit
            }
            when (val r = container.adminRepository.listReports()) {
                is ApiResult.Success -> _state.update { it.copy(reports = r.data) }
                is ApiResult.Error -> Unit
            }
            when (val l = container.adminRepository.fetchAuditLogs()) {
                is ApiResult.Success -> _state.update { it.copy(auditLogs = l.data) }
                is ApiResult.Error -> Unit
            }
            _state.update { it.copy(isLoading = false) }
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            when (val res = container.adminRepository.listUsers(query)) {
                is ApiResult.Success -> _state.update { it.copy(users = res.data) }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = res.messageFa) }
            }
        }
    }

    fun toggleUserStatus(user: AdminUserRow) {
        val next = if (user.status == "suspended") "active" else "suspended"
        viewModelScope.launch {
            when (val res = container.adminRepository.setUserStatus(user.userId, next)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(statusMessage = if (next == "suspended") "حساب مسدود شد." else "حساب فعال شد.")
                    }
                    loadAll()
                }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = res.messageFa) }
            }
        }
    }

    fun resolveReport(reportId: String, status: String) {
        viewModelScope.launch {
            when (val res = container.adminRepository.resolveReport(reportId, status)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(statusMessage = "وضعیت گزارش به‌روزرسانی شد.") }
                    loadAll()
                }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = res.messageFa) }
            }
        }
    }

    fun publishAnnouncement(title: String, body: String) {
        viewModelScope.launch {
            when (val res = container.adminRepository.publishAnnouncement(title, body)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(statusMessage = "اطلاعیه عمومی منتشر شد.") }
                    loadAll()
                }
                is ApiResult.Error -> _state.update { it.copy(errorMessage = res.messageFa) }
            }
        }
    }

    fun changeAdminPassword(current: String, newPass: String, confirm: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            when (val res = container.adminRepository.changePassword(current, newPass, confirm)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(isLoading = false, statusMessage = res.data) }
                    onSuccess()
                }
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, errorMessage = res.messageFa) }
            }
        }
    }

    fun requestAdminPhoneChange(currentPassword: String, newPhone: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            when (val res = container.adminRepository.requestPhoneChange(currentPassword, newPhone)) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        isLoading = false,
                        phoneChangeOtpSent = true,
                        pendingNewAdminPhone = res.data.newPhone,
                        statusMessage = res.data.messageFa
                    )
                }
                is ApiResult.Error -> _state.update {
                    it.copy(isLoading = false, errorMessage = res.messageFa)
                }
            }
        }
    }

    fun verifyAdminPhoneChange(otpCode: String, onUpdated: () -> Unit) {
        val targetPhone = _state.value.pendingNewAdminPhone
        if (targetPhone.isBlank()) {
            _state.update { it.copy(errorMessage = "ابتدا شماره جدید را وارد و کد تأیید دریافت کنید.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            when (val res = container.adminRepository.verifyPhoneChange(targetPhone, otpCode)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            currentAdminPhone = res.data.first,
                            phoneChangeOtpSent = false,
                            pendingNewAdminPhone = "",
                            statusMessage = res.data.second
                        )
                    }
                    onUpdated()
                }
                is ApiResult.Error -> _state.update {
                    it.copy(isLoading = false, errorMessage = res.messageFa)
                }
            }
        }
    }

    fun resetPhoneChangeFlow() {
        _state.update {
            it.copy(
                phoneChangeOtpSent = false,
                pendingNewAdminPhone = "",
                errorMessage = null,
                statusMessage = null
            )
        }
    }

    fun clearNotices() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
