package com.example.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.data.model.CallState
import com.example.ui.screens.admin.AdminDashboardScreen
import com.example.ui.screens.admin.AdminPasswordChangeScreen
import com.example.ui.screens.auth.AdminLoginScreen
import com.example.ui.screens.auth.AdminPasswordSetupScreen
import com.example.ui.screens.auth.OtpVerificationScreen
import com.example.ui.screens.auth.PhoneAuthScreen
import com.example.ui.screens.auth.SplashScreen
import com.example.ui.screens.auth.UsernameSetupScreen
import com.example.ui.screens.calls.IncomingVoiceCallScreen
import com.example.ui.screens.calls.VoiceCallScreen
import com.example.ui.screens.chat.PrivateChatScreen
import com.example.ui.screens.contacts.EditProfileScreen
import com.example.ui.screens.contacts.ExactPhoneSearchScreen
import com.example.ui.screens.contacts.ProfileSetupScreen
import com.example.ui.screens.contacts.UserProfileScreen
import com.example.ui.screens.home.HomeDashboardScreen
import com.example.ui.screens.settings.AboutUsScreen
import com.example.ui.screens.settings.BlockedUsersScreen
import com.example.ui.screens.settings.NotificationsScreen
import com.example.ui.screens.settings.PrivacySettingsScreen
import com.example.ui.screens.settings.ReportUserScreen
import com.example.ui.screens.settings.SupportScreen
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.MainViewModel

object RitaRoutes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val REGISTER = "register"
    const val LOGIN = "login"
    const val OTP = "otp"
    const val USERNAME_SETUP = "username_setup"
    const val PROFILE_SETUP = "profile_setup"
    const val ADMIN_SETUP = "admin_setup"
    const val ADMIN_LOGIN = "admin_login"
    const val ADMIN_LOGIN_PREFILLED = "admin_login_prefilled"
    const val HOME = "home"
    const val EXACT_SEARCH = "exact_search"
    const val PROFILE = "profile"
    const val EDIT_PROFILE = "edit_profile"
    const val CHAT = "chat/{conversationId}/{peerUserId}/{peerName}"
    const val VOICE_CALL = "voice_call"
    const val INCOMING_CALL = "incoming_call/{callerName}"
    const val NOTIFICATIONS = "notifications"
    const val PRIVACY = "privacy"
    const val BLOCKED = "blocked"
    const val REPORT = "report/{peerUserId}/{peerName}"
    const val SUPPORT = "support"
    const val ABOUT = "about"
    const val ADMIN_DASHBOARD = "admin_dashboard"
    const val ADMIN_PASSWORD = "admin_password"

    fun chatRoute(conversationId: String, peerUserId: String, peerName: String): String =
        "chat/${Uri.encode(conversationId)}/${Uri.encode(peerUserId)}/${Uri.encode(peerName)}"

    fun reportRoute(peerUserId: String, peerName: String): String =
        "report/${Uri.encode(peerUserId)}/${Uri.encode(peerName)}"
}

@Composable
fun RitaNavGraph(container: AppContainer) {
    val navController = rememberNavController()
    val authVm = remember { AuthViewModel(container) }
    val mainVm = remember { MainViewModel(container) }
    val chatVm = remember { ChatViewModel(container) }
    val adminVm = remember { AdminViewModel(container) }

    val authState by authVm.state.collectAsStateWithLifecycle()
    val homeState by mainVm.state.collectAsStateWithLifecycle()
    val chatState by chatVm.state.collectAsStateWithLifecycle()
    val adminState by adminVm.state.collectAsStateWithLifecycle()
    val activeCall by mainVm.activeCall.collectAsStateWithLifecycle()

    // Navigate automatically to incoming call screen if signaling emits ringing
    LaunchedEffect(activeCall.state) {
        if (activeCall.state == CallState.INCOMING_RINGING) {
            navController.navigate("incoming_call/${Uri.encode(activeCall.peerName.ifBlank { "مخاطب" })}")
        }
    }

    NavHost(navController = navController, startDestination = RitaRoutes.SPLASH) {
        composable(RitaRoutes.SPLASH) {
            SplashScreen(
                onResolveSession = {
                    authVm.restoreSessionOnLaunch { hasSession, isAdmin, needsUsernameSetup, needsProfileSetup ->
                        when {
                            hasSession && isAdmin -> {
                                mainVm.loadDashboard()
                                adminVm.refreshAdminAccessForHome()
                                navController.navigate(RitaRoutes.HOME) {
                                    popUpTo(RitaRoutes.SPLASH) { inclusive = true }
                                }
                            }
                            hasSession && needsUsernameSetup -> {
                                authVm.clearMessages()
                                navController.navigate(RitaRoutes.USERNAME_SETUP) {
                                    popUpTo(RitaRoutes.SPLASH) { inclusive = true }
                                }
                            }
                            hasSession && needsProfileSetup -> {
                                mainVm.clearAvatarFailure()
                                navController.navigate(RitaRoutes.PROFILE_SETUP) {
                                    popUpTo(RitaRoutes.SPLASH) { inclusive = true }
                                }
                            }
                            hasSession -> {
                                mainVm.loadDashboard()
                                navController.navigate(RitaRoutes.HOME) {
                                    popUpTo(RitaRoutes.SPLASH) { inclusive = true }
                                }
                            }
                            else -> {
                                authVm.clearMessages()
                                navController.navigate(RitaRoutes.REGISTER) {
                                    popUpTo(RitaRoutes.SPLASH) { inclusive = true }
                                }
                            }
                        }
                    }
                }
            )
        }

        composable(RitaRoutes.WELCOME) {
            PhoneAuthScreen(
                isRegistration = true,
                state = authState,
                onSelectCountry = authVm::selectCountry,
                onPhoneChange = authVm::updatePhone,
                onSubmit = {
                    authVm.submitPhoneOrCheckAdmin(
                        purpose = "register",
                        onOtpSent = { navController.navigate(RitaRoutes.OTP) },
                        onAdminSetupRequired = { navController.navigate(RitaRoutes.ADMIN_SETUP) },
                        onAdminLoginRequired = { navController.navigate(RitaRoutes.ADMIN_LOGIN_PREFILLED) }
                    )
                },
                onBack = null
            )
        }

        composable(RitaRoutes.REGISTER) {
            PhoneAuthScreen(
                isRegistration = true,
                state = authState,
                onSelectCountry = authVm::selectCountry,
                onPhoneChange = authVm::updatePhone,
                onSubmit = {
                    authVm.submitPhoneOrCheckAdmin(
                        purpose = "register",
                        onOtpSent = { navController.navigate(RitaRoutes.OTP) },
                        onAdminSetupRequired = { navController.navigate(RitaRoutes.ADMIN_SETUP) },
                        onAdminLoginRequired = { navController.navigate(RitaRoutes.ADMIN_LOGIN_PREFILLED) }
                    )
                },
                onBack = null
            )
        }

        composable(RitaRoutes.LOGIN) {
            PhoneAuthScreen(
                isRegistration = true,
                state = authState,
                onSelectCountry = authVm::selectCountry,
                onPhoneChange = authVm::updatePhone,
                onSubmit = {
                    authVm.submitPhoneOrCheckAdmin(
                        purpose = "login",
                        onOtpSent = { navController.navigate(RitaRoutes.OTP) },
                        onAdminSetupRequired = { navController.navigate(RitaRoutes.ADMIN_SETUP) },
                        onAdminLoginRequired = { navController.navigate(RitaRoutes.ADMIN_LOGIN_PREFILLED) }
                    )
                },
                onBack = null
            )
        }

        composable(RitaRoutes.OTP) {
            OtpVerificationScreen(
                state = authState,
                onOtpChange = authVm::updateOtpCode,
                onVerify = {
                    authVm.verifyOtp { session ->
                        mainVm.resetState()
                        if (session.username.isBlank()) {
                            authVm.clearMessages()
                            navController.navigate(RitaRoutes.USERNAME_SETUP) {
                                popUpTo(RitaRoutes.REGISTER) { inclusive = true }
                            }
                        } else if (session.profileCompleted) {
                            mainVm.loadDashboard()
                            navController.navigate(RitaRoutes.HOME) {
                                popUpTo(RitaRoutes.REGISTER) { inclusive = true }
                            }
                        } else {
                            mainVm.clearAvatarFailure()
                            navController.navigate(RitaRoutes.PROFILE_SETUP) {
                                popUpTo(RitaRoutes.REGISTER) { inclusive = true }
                            }
                        }
                    }
                },
                onResend = { authVm.requestOtp(authState.otpPurpose) {} },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.USERNAME_SETUP) {
            UsernameSetupScreen(
                phoneE164 = authState.session?.phoneE164.orEmpty(),
                isLoading = authState.isLoading,
                errorMessage = authState.errorMessage,
                onSaveUsername = { username ->
                    authVm.claimUsername(username) {
                        mainVm.loadDashboard()
                        navController.navigate(RitaRoutes.HOME) {
                            popUpTo(RitaRoutes.USERNAME_SETUP) { inclusive = true }
                        }
                    }
                },
                onClearError = { authVm.clearMessages() }
            )
        }

        composable(RitaRoutes.PROFILE_SETUP) {
            val session = authState.session
            ProfileSetupScreen(
                phoneE164 = session?.phoneE164.orEmpty(),
                initialDisplayName = session?.displayName.orEmpty(),
                initialAvatarUrl = session?.avatarUrl,
                isLoading = homeState.isLoading,
                errorMessage = homeState.errorMessage,
                avatarUploadFailed = homeState.avatarUploadFailed,
                onSubmit = { name, bio, uri, skipPhoto ->
                    mainVm.saveProfile(
                        displayName = name,
                        bio = bio,
                        selectedImageUri = uri,
                        removeExistingAvatar = false,
                        skipPhotoOnUploadFailure = skipPhoto
                    ) { savedProfile ->
                        authVm.syncSessionProfile(savedProfile)
                        mainVm.loadDashboard()
                        navController.navigate(RitaRoutes.HOME) {
                            popUpTo(RitaRoutes.PROFILE_SETUP) { inclusive = true }
                        }
                    }
                },
                onClearError = {
                    mainVm.clearNotices()
                    mainVm.clearAvatarFailure()
                }
            )
        }

        composable(RitaRoutes.ADMIN_SETUP) {
            AdminPasswordSetupScreen(
                state = authState,
                onCreatePassword = { newPass, confirmPass ->
                    authVm.setupAdminInitialPassword(
                        newPassword = newPass,
                        confirmPassword = confirmPass,
                        onAdminAuthenticated = {
                            mainVm.resetState()
                            mainVm.loadDashboard()
                            adminVm.refreshAdminAccessForHome()
                            navController.navigate(RitaRoutes.HOME) {
                                popUpTo(RitaRoutes.REGISTER) { inclusive = true }
                            }
                        },
                        onAlreadyInitialized = {
                            navController.navigate(RitaRoutes.ADMIN_LOGIN_PREFILLED) {
                                popUpTo(RitaRoutes.ADMIN_SETUP) { inclusive = true }
                            }
                        }
                    )
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.ADMIN_LOGIN_PREFILLED) {
            AdminLoginScreen(
                state = authState,
                prefilledPhone = authState.knownAdminPhone,
                onLogin = { phone, password ->
                    authVm.loginAdmin(phone, password) {
                        mainVm.resetState()
                        mainVm.loadDashboard()
                        adminVm.refreshAdminAccessForHome()
                        navController.navigate(RitaRoutes.HOME) {
                            popUpTo(RitaRoutes.REGISTER) { inclusive = true }
                        }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.ADMIN_LOGIN) {
            AdminLoginScreen(
                state = authState,
                onLogin = { phone, password ->
                    authVm.loginAdmin(phone, password) {
                        mainVm.resetState()
                        mainVm.loadDashboard()
                        adminVm.refreshAdminAccessForHome()
                        navController.navigate(RitaRoutes.HOME) {
                            popUpTo(RitaRoutes.REGISTER) { inclusive = true }
                        }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.HOME) {
            LaunchedEffect(authState.session?.userId) {
                adminVm.refreshAdminAccessForHome()
            }
            HomeDashboardScreen(
                state = homeState,
                onRefresh = { mainVm.loadDashboard() },
                onOpenChat = { convId, peerId, peerName ->
                    navController.navigate(RitaRoutes.chatRoute(convId, peerId, peerName))
                },
                onStartVoiceCall = { peerId, peerName ->
                    mainVm.startCall(peerId, peerName)
                    navController.navigate(RitaRoutes.VOICE_CALL)
                },
                onOpenExactSearch = { navController.navigate(RitaRoutes.EXACT_SEARCH) },
                onOpenNotifications = { navController.navigate(RitaRoutes.NOTIFICATIONS) },
                onOpenProfile = { navController.navigate(RitaRoutes.PROFILE) },
                onOpenEditProfile = {
                    mainVm.clearNotices()
                    mainVm.clearAvatarFailure()
                    navController.navigate(RitaRoutes.EDIT_PROFILE)
                },
                onOpenPrivacy = { navController.navigate(RitaRoutes.PRIVACY) },
                onOpenBlocked = {
                    mainVm.loadBlockedUsers()
                    navController.navigate(RitaRoutes.BLOCKED)
                },
                onOpenSupport = { navController.navigate(RitaRoutes.SUPPORT) },
                onOpenAbout = { navController.navigate(RitaRoutes.ABOUT) },
                onSyncContacts = { mainVm.syncContacts(authState.selectedCountry.isoCode) },
                onToggleDiscovery = { enabled ->
                    mainVm.updatePrivacy(homeState.privacySettings.copy(allowContactDiscovery = enabled))
                },
                showAdminPanelButton = adminState.canShowAdminButton,
                onOpenAdminPanel = {
                    adminVm.clearNotices()
                    navController.navigate(RitaRoutes.ADMIN_DASHBOARD)
                },
                onLogout = {
                    authVm.logout {
                        adminVm.clearAdminAccess()
                        mainVm.resetState()
                        navController.navigate(RitaRoutes.REGISTER) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(RitaRoutes.EXACT_SEARCH) {
            ExactPhoneSearchScreen(
                state = homeState,
                onSearch = { country, phone -> mainVm.searchExactPhone(country, phone) },
                onOpenChat = { peerId, peerName ->
                    navController.navigate(RitaRoutes.chatRoute(peerId, peerId, peerName))
                },
                onStartCall = { peerId, peerName ->
                    mainVm.startCall(peerId, peerName)
                    navController.navigate(RitaRoutes.VOICE_CALL)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.PROFILE) {
            UserProfileScreen(
                profile = homeState.profile,
                onEditProfile = { navController.navigate(RitaRoutes.EDIT_PROFILE) },
                onOpenPrivacy = { navController.navigate(RitaRoutes.PRIVACY) },
                onOpenBlocked = {
                    mainVm.loadBlockedUsers()
                    navController.navigate(RitaRoutes.BLOCKED)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.EDIT_PROFILE) {
            EditProfileScreen(
                profile = homeState.profile,
                isLoading = homeState.isLoading,
                errorMessage = homeState.errorMessage,
                avatarUploadFailed = homeState.avatarUploadFailed,
                onSave = { name, bio, uri, removeAvatar, skipPhoto ->
                    mainVm.saveProfile(
                        displayName = name,
                        bio = bio,
                        selectedImageUri = uri,
                        removeExistingAvatar = removeAvatar,
                        skipPhotoOnUploadFailure = skipPhoto
                    ) { savedProfile ->
                        authVm.syncSessionProfile(savedProfile)
                        navController.popBackStack()
                    }
                },
                onClearError = {
                    mainVm.clearNotices()
                    mainVm.clearAvatarFailure()
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = RitaRoutes.CHAT,
            arguments = listOf(
                navArgument("conversationId") { type = NavType.StringType },
                navArgument("peerUserId") { type = NavType.StringType },
                navArgument("peerName") { type = NavType.StringType }
            )
        ) { entry ->
            val convId = entry.arguments?.getString("conversationId").orEmpty()
            val peerId = entry.arguments?.getString("peerUserId").orEmpty()
            val peerName = Uri.decode(entry.arguments?.getString("peerName").orEmpty())
            LaunchedEffect(convId) {
                chatVm.openConversation(convId, peerId, peerName)
            }
            PrivateChatScreen(
                state = chatState,
                currentUserId = chatVm.currentUserId,
                onInputChange = chatVm::updateInput,
                onSend = chatVm::sendMessage,
                onStartVoiceCall = {
                    mainVm.startCall(peerId, peerName)
                    navController.navigate(RitaRoutes.VOICE_CALL)
                },
                onBlockUser = {
                    mainVm.blockUser(peerId)
                    navController.popBackStack()
                },
                onReportUser = {
                    navController.navigate(RitaRoutes.reportRoute(peerId, peerName))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.VOICE_CALL) {
            VoiceCallScreen(
                call = activeCall,
                onToggleMute = mainVm::toggleMute,
                onToggleSpeaker = mainVm::toggleSpeaker,
                onEndCall = {
                    mainVm.endCall()
                    mainVm.resetCall()
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = RitaRoutes.INCOMING_CALL,
            arguments = listOf(navArgument("callerName") { type = NavType.StringType })
        ) { entry ->
            val callerName = Uri.decode(entry.arguments?.getString("callerName").orEmpty())
            IncomingVoiceCallScreen(
                callerName = callerName,
                onAccept = {
                    mainVm.acceptCall()
                    navController.navigate(RitaRoutes.VOICE_CALL) {
                        popUpTo(RitaRoutes.INCOMING_CALL) { inclusive = true }
                    }
                },
                onReject = {
                    mainVm.rejectCall()
                    mainVm.resetCall()
                    navController.popBackStack()
                }
            )
        }

        composable(RitaRoutes.NOTIFICATIONS) {
            NotificationsScreen(
                notifications = homeState.notifications,
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.PRIVACY) {
            PrivacySettingsScreen(
                settings = homeState.privacySettings,
                statusMessage = homeState.statusMessage,
                onUpdate = mainVm::updatePrivacy,
                onRequestDeletion = {
                    mainVm.requestAccountDeletion {
                        authVm.logout {
                            mainVm.resetState()
                            navController.navigate(RitaRoutes.REGISTER) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.BLOCKED) {
            BlockedUsersScreen(
                blockedUsers = homeState.blockedUsers,
                onUnblock = mainVm::unblockUser,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = RitaRoutes.REPORT,
            arguments = listOf(
                navArgument("peerUserId") { type = NavType.StringType },
                navArgument("peerName") { type = NavType.StringType }
            )
        ) { entry ->
            val peerId = entry.arguments?.getString("peerUserId").orEmpty()
            val peerName = Uri.decode(entry.arguments?.getString("peerName").orEmpty())
            ReportUserScreen(
                peerName = peerName,
                isLoading = homeState.isLoading,
                errorMessage = homeState.errorMessage,
                onSubmit = { reason, details ->
                    mainVm.submitReport(peerId, reason, details) {
                        navController.popBackStack()
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RitaRoutes.SUPPORT) {
            SupportScreen(onBack = { navController.popBackStack() })
        }

        composable(RitaRoutes.ABOUT) {
            AboutUsScreen(onBack = { navController.popBackStack() })
        }

        // Backend-verified Administrator Panel (never reachable by normal users)
        composable(RitaRoutes.ADMIN_DASHBOARD) {
            LaunchedEffect(Unit) {
                adminVm.verifyAccessForAdminRoute(
                    onAllowed = { adminVm.loadAll() },
                    onDenied = { isAuthenticated ->
                        val fallback = if (isAuthenticated) RitaRoutes.HOME else RitaRoutes.REGISTER
                        navController.navigate(fallback) {
                            popUpTo(RitaRoutes.ADMIN_DASHBOARD) { inclusive = true }
                        }
                    }
                )
            }
            if (!adminState.accessVerified) {
                androidx.compose.foundation.layout.Box(
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                    modifier = androidx.compose.ui.Modifier.fillMaxSize()
                ) {
                    androidx.compose.material3.CircularProgressIndicator()
                }
            } else {
                AdminDashboardScreen(
                    state = adminState,
                    onRefresh = adminVm::loadAll,
                    onSearchUsers = adminVm::searchUsers,
                    onToggleUserStatus = adminVm::toggleUserStatus,
                    onResolveReport = adminVm::resolveReport,
                    onPublishAnnouncement = adminVm::publishAnnouncement,
                    onChangePassword = { current, newPass, confirm, onCleared ->
                        adminVm.changeAdminPassword(current, newPass, confirm) {
                            onCleared()
                        }
                    },
                    onRequestPhoneChange = { currentPass, newPhone ->
                        adminVm.requestAdminPhoneChange(currentPass, newPhone)
                    },
                    onVerifyPhoneChange = { otpCode, onCleared ->
                        adminVm.verifyAdminPhoneChange(otpCode) {
                            authVm.syncKnownAdminPhone()
                            onCleared()
                        }
                    },
                    onResetPhoneChange = adminVm::resetPhoneChangeFlow,
                    onOpenChangePassword = {
                        adminVm.clearNotices()
                        navController.navigate(RitaRoutes.ADMIN_PASSWORD)
                    },
                    onBack = { navController.popBackStack() },
                    onLogout = {
                        authVm.logout {
                            adminVm.clearAdminAccess()
                            mainVm.resetState()
                            navController.navigate(RitaRoutes.REGISTER) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                )
            }
        }

        composable(RitaRoutes.ADMIN_PASSWORD) {
            LaunchedEffect(Unit) {
                adminVm.verifyAccessForAdminRoute(
                    onDenied = { isAuthenticated ->
                        val fallback = if (isAuthenticated) RitaRoutes.HOME else RitaRoutes.REGISTER
                        navController.navigate(fallback) {
                            popUpTo(RitaRoutes.ADMIN_PASSWORD) { inclusive = true }
                        }
                    }
                )
            }
            if (!adminState.accessVerified) {
                androidx.compose.foundation.layout.Box(
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                    modifier = androidx.compose.ui.Modifier.fillMaxSize()
                ) {
                    androidx.compose.material3.CircularProgressIndicator()
                }
            } else {
                AdminPasswordChangeScreen(
                    state = adminState,
                    onChangePassword = { current, newPass, confirm ->
                        adminVm.changeAdminPassword(current, newPass, confirm) {
                            navController.popBackStack()
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
