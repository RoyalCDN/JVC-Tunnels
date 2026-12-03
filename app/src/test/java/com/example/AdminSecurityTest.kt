package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AdminForbiddenException
import com.example.data.AdminRepository
import com.example.data.AdminSessionManager
import com.example.data.CachedServerEntity
import com.example.data.DatabaseHelper
import com.example.data.InMemoryTokenStorage
import com.example.data.ServerRepository
import com.example.data.SubscriptionManager
import com.example.data.UserRole
import com.example.model.Announcement
import com.example.model.PublishedSubscription
import com.example.model.ServerFolder
import com.example.model.UserProfile
import com.example.model.VpnServerConfig
import com.example.model.VpnSettingsState
import com.example.ui.AdminAccessDeniedScreen
import com.example.ui.AdminPanelScreen
import com.example.ui.AdminViewModel
import com.example.ui.ProfileScreen
import com.example.ui.SettingsScreen
import com.example.ui.stringsFor
import com.example.ui.theme.JvcTunnelTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminSecurityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var dbHelper: DatabaseHelper
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var sessionManager: AdminSessionManager
    private lateinit var firestore: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var adminRepository: AdminRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        auth = FirebaseAuth.getInstance().apply { signOut() }
        firestore = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        dbHelper = Room.inMemoryDatabaseBuilder(context, DatabaseHelper::class.java)
            .allowMainThreadQueries()
            .build()
        tokenStorage = InMemoryTokenStorage()
        sessionManager = AdminSessionManager(tokenStorage)
        adminRepository = AdminRepository(
            db = firestore,
            dbHelper = dbHelper,
            auth = auth,
            sessionManager = sessionManager
        )
    }

    @After
    fun tearDown() {
        dbHelper.close()
    }

    private fun renderProfile(
        isSignedIn: Boolean,
        isAdmin: Boolean,
        userProfile: UserProfile? = null,
        onOpenAdminPanel: () -> Unit = {}
    ) {
        composeRule.setContent {
            JvcTunnelTheme {
                ProfileScreen(
                    userProfile = userProfile,
                    userSubscriptions = emptyList(),
                    selectedServer = null,
                    appUserCount = 12,
                    isSignedIn = isSignedIn,
                    isAdmin = isAdmin,
                    settings = VpnSettingsState(deviceId = "dev_test_001"),
                    publicIpInfo = null,
                    speedTestResult = null,
                    isRunningTool = false,
                    logs = emptyList(),
                    history = emptyList(),
                    strings = stringsFor("en"),
                    showSettingsSubScreen = false,
                    onShowSettingsSubScreenChange = {},
                    onOpenSubscriptionsTab = {},
                    onRefreshAllSubscriptions = {},
                    onThemeModeChange = {},
                    onLanguageChange = {},
                    onNavStyleChange = {},
                    onShowPublicIpChange = {},
                    onCheckPublicIp = {},
                    onTunModeChange = {},
                    onSaveLocalPorts = { _, _ -> },
                    onBypassLanChange = {},
                    onIpv6Change = {},
                    onAutoRouteChange = {},
                    onSaveDns = { _, _ -> },
                    onSaveRemoteDns = {},
                    onFakeDnsChange = {},
                    onDnsRoutingChange = {},
                    onRouteModeChange = {},
                    onToggleDisallowedApp = {},
                    onConnectionTimeoutChange = {},
                    onAutoReconnectChange = {},
                    onNetworkMonitoringChange = {},
                    onLogLevelChange = {},
                    onAllowInsecureTlsChange = {},
                    onPreferredProtocolChange = {},
                    onRunSpeedTest = {},
                    onPingAll = {},
                    onClearLogs = {},
                    onClearCache = {},
                    onShowMessage = {},
                    onSignInAccount = {},
                    onSignOutAccount = {},
                    onOpenAdminPanel = onOpenAdminPanel
                )
            }
        }
    }

    // Case 1: Normal user opens Profile -> Admin Panel is hidden
    @Test
    fun `case 1 normal user opens Profile and Settings - Admin Panel is hidden`() {
        renderProfile(
            isSignedIn = false,
            isAdmin = false,
            userProfile = null
        )
        composeRule.onNodeWithTag("profile_signin_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_panel_entry").assertDoesNotExist()
        composeRule.onNodeWithTag("profile_lock_admin_btn").assertDoesNotExist()
    }

    @Test
    fun `case 1 signed-in non-admin user opens Profile - Admin Panel is hidden`() {
        val regularProfile = UserProfile(
            id = "user_1",
            userId = "user_1",
            displayName = "Regular User",
            email = "alice@example.com",
            role = "user"
        )
        renderProfile(
            isSignedIn = true,
            isAdmin = false,
            userProfile = regularProfile
        )
        composeRule.onNodeWithTag("profile_signout_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_panel_entry").assertDoesNotExist()
    }

    @Test
    fun `case 1 normal user opens Settings - Admin Panel and Logout are hidden`() {
        composeRule.setContent {
            JvcTunnelTheme {
                SettingsScreen(
                    isAdmin = false,
                    settings = VpnSettingsState(deviceId = "dev_test_001"),
                    publicIpInfo = null,
                    speedTestResult = null,
                    isRunningTool = false,
                    logs = emptyList(),
                    history = emptyList(),
                    strings = stringsFor("en"),
                    onThemeModeChange = {},
                    onLanguageChange = {},
                    onNavStyleChange = {},
                    onShowPublicIpChange = {},
                    onCheckPublicIp = {},
                    onTunModeChange = {},
                    onSaveLocalPorts = { _, _ -> },
                    onBypassLanChange = {},
                    onIpv6Change = {},
                    onAutoRouteChange = {},
                    onSaveDns = { _, _ -> },
                    onSaveRemoteDns = {},
                    onFakeDnsChange = {},
                    onDnsRoutingChange = {},
                    onRouteModeChange = {},
                    onToggleDisallowedApp = {},
                    onConnectionTimeoutChange = {},
                    onAutoReconnectChange = {},
                    onNetworkMonitoringChange = {},
                    onLogLevelChange = {},
                    onAllowInsecureTlsChange = {},
                    onPreferredProtocolChange = {},
                    onRunSpeedTest = {},
                    onPingAll = {},
                    onClearLogs = {},
                    onClearCache = {},
                    onShowMessage = {},
                    onOpenAdminPanel = {},
                    onSignOutAccount = {}
                )
            }
        }
        composeRule.onNodeWithTag("admin_panel_entry").assertDoesNotExist()
        composeRule.onNodeWithTag("logout_button").assertDoesNotExist()
    }

    // Case 2: Normal user manually opens Admin Dashboard -> Access denied
    @Test
    fun `case 2 normal user opens Admin Dashboard route directly - Access denied`() {
        val serverRepository = ServerRepository(
            db = firestore,
            dbHelper = dbHelper,
            auth = auth
        )
        val adminViewModel = AdminViewModel(
            adminRepository = adminRepository,
            subscriptionManager = SubscriptionManager(
                db = firestore,
                serverRepository = serverRepository,
                dbHelper = dbHelper,
                auth = auth
            )
        )
        var backInvoked = false
        composeRule.setContent {
            JvcTunnelTheme {
                AdminPanelScreen(
                    adminViewModel = adminViewModel,
                    language = "en",
                    isAuthorizedAdmin = false,
                    onBack = { backInvoked = true }
                )
            }
        }

        composeRule.onNodeWithTag("admin_access_denied").assertIsDisplayed()
        composeRule.onNodeWithText("403 • Access Denied").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_add_server_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_tab_users").assertDoesNotExist()

        composeRule.onNodeWithTag("admin_denied_back_btn").performClick()
        assertTrue(backInvoked)
    }

    @Test
    fun `case 2 standalone denied screen renders Khmer localization cleanly`() {
        composeRule.setContent {
            JvcTunnelTheme {
                AdminAccessDeniedScreen(language = "km", onBack = {})
            }
        }
        composeRule.onNodeWithTag("admin_access_denied").assertIsDisplayed()
        composeRule.onNodeWithText("403 • ការចូលប្រើត្រូវបានបដិសេធ").assertIsDisplayed()
    }

    // Case 3: Normal user calls admin API -> HTTP 403 Forbidden
    @Test
    fun `case 3 unauthorized user calls AdminRepository endpoints - returns HTTP 403`() = runTest {
        val folderRes = adminRepository.saveFolder(
            ServerFolder(id = "metfone", name = "Metfone", carrierTag = "Metfone")
        )
        assertForbidden403(folderRes)

        val saveSrvRes = adminRepository.saveServer(sampleServer("srv_unauthorized"))
        assertForbidden403(saveSrvRes)

        val delSrvRes = adminRepository.deleteServer("srv_existing")
        assertForbidden403(delSrvRes)

        val toggleSrvRes = adminRepository.toggleServerEnabled("srv_existing", false)
        assertForbidden403(toggleSrvRes)

        val subRes = adminRepository.savePublishedSubscription(
            PublishedSubscription(id = "sub_1", name = "Test", url = "https://example.com/sub")
        )
        assertForbidden403(subRes)

        val delSubRes = adminRepository.deletePublishedSubscription("sub_1")
        assertForbidden403(delSubRes)

        val userRes = adminRepository.updateUserAccess("uid_target", "premium", "active", null)
        assertForbidden403(userRes)

        val annRes = adminRepository.saveAnnouncement(
            Announcement(id = "ann_1", title = "Hi", message = "Body", priority = "info", enabled = true)
        )
        assertForbidden403(annRes)

        val delAnnRes = adminRepository.deleteAnnouncement("ann_1")
        assertForbidden403(delAnnRes)

        val usersFlowFailure = runCatching { adminRepository.observeAllUsers().first() }.exceptionOrNull()
        assertTrue(usersFlowFailure is AdminForbiddenException)
        assertEquals(403, (usersFlowFailure as AdminForbiddenException).httpStatusCode)

        val serversFlowFailure = runCatching { adminRepository.observeAllServers().first() }.exceptionOrNull()
        assertTrue(serversFlowFailure is AdminForbiddenException)
        assertEquals(403, (serversFlowFailure as AdminForbiddenException).httpStatusCode)
    }

    // Case 4: Unauthorized user cannot add/delete servers or escalate role via local tampering
    @Test
    fun `case 4 unauthorized user cannot escalate role via local storage tampering or mutate servers`() = runTest {
        dbHelper.cachedServerDao().upsertAll(
            listOf(
                CachedServerEntity(
                    id = "srv_protected_1",
                    userId = ServerRepository.SYSTEM_OWNER_ID,
                    name = "SG Official Node",
                    folderId = "metfone",
                    carrierGroup = "Metfone",
                    countryCode = "SG",
                    host = "sg.example.com",
                    port = 443L,
                    protocol = "VLESS",
                    transport = "WS",
                    security = "TLS",
                    uuid = "11111111-1111-1111-1111-111111111111",
                    alterId = 0L,
                    wsPath = "/vless",
                    wsHost = "sg.example.com",
                    sni = "sg.example.com",
                    publicKey = null,
                    shortId = null,
                    flow = null,
                    method = null,
                    headerType = null,
                    tier = "free",
                    enabled = true,
                    favorite = false,
                    sourceType = "PUBLISHED",
                    sortOrder = 1L
                )
            )
        )

        // Attacker tampers with encrypted token storage blob directly
        val now = System.currentTimeMillis()
        tokenStorage.writeEncryptedSession(
            """
            {
              "uid": "attacker_uid",
              "email": "sovannloch@gmail.com",
              "role": "ADMIN",
              "issuedAtMillis": $now,
              "expiresAtMillis": ${now + 3_600_000L},
              "sessionId": "forged-session",
              "tokenFingerprint": "forged-fp"
            }
            """.trimIndent()
        )

        // Validation against current unauthenticated / normal user UID fails closed and wipes payload
        val restoredForAnon = sessionManager.restoreAndValidate(null, null)
        assertNull(restoredForAnon)
        assertNull(tokenStorage.readEncryptedSession())
        assertEquals(UserRole.USER, sessionManager.currentRole())

        // Validation against a different authenticated user UID also fails closed
        tokenStorage.writeEncryptedSession(
            """
            {
              "uid": "sovann_admin_uid",
              "email": "sovannloch@gmail.com",
              "role": "ADMIN",
              "issuedAtMillis": $now,
              "expiresAtMillis": ${now + 3_600_000L},
              "sessionId": "forged-session",
              "tokenFingerprint": "forged-fp"
            }
            """.trimIndent()
        )
        val restoredForAlice = sessionManager.restoreAndValidate("alice_uid", "alice@example.com")
        assertNull(restoredForAlice)
        assertNull(tokenStorage.readEncryptedSession())
        assertEquals(UserRole.USER, sessionManager.currentRole())

        // Expired session fails closed even when UID & email match
        tokenStorage.writeEncryptedSession(
            """
            {
              "uid": "sovann_admin_uid",
              "email": "sovannloch@gmail.com",
              "role": "ADMIN",
              "issuedAtMillis": ${now - 7_200_000L},
              "expiresAtMillis": ${now - 1_000L},
              "sessionId": "expired-session",
              "tokenFingerprint": "expired-fp"
            }
            """.trimIndent()
        )
        val restoredExpired = sessionManager.restoreAndValidate("sovann_admin_uid", "sovannloch@gmail.com")
        assertNull(restoredExpired)
        assertEquals("Admin session expired", sessionManager.lastRevocationReason.value)
        assertEquals(UserRole.USER, sessionManager.currentRole())

        // Attempting to add or delete server fails with 403 and leaves Room database completely untouched
        assertForbidden403(adminRepository.saveServer(sampleServer("srv_injected")))
        assertForbidden403(adminRepository.deleteServer("srv_protected_1"))

        val remainingServers = dbHelper.cachedServerDao().observeAllSystemServers().first()
        assertEquals(1, remainingServers.size)
        assertEquals("srv_protected_1", remainingServers.first().id)
        assertNull(dbHelper.cachedServerDao().getById("srv_injected"))
    }

    // Case 5: Valid administrator logs in -> Admin Panel becomes accessible
    @Test
    fun `case 5 valid administrator logs in - verified session issued and Admin Panel accessible`() {
        val issued = sessionManager.issueVerifiedSession(
            uid = "admin_uid_001",
            email = "sovannloch@gmail.com",
            idToken = "firebase_server_jwt_token_value"
        )
        assertEquals(UserRole.ADMIN, issued.role)
        assertEquals(UserRole.ADMIN, sessionManager.currentRole())
        assertTrue(sessionManager.isSessionValid("admin_uid_001", "sovannloch@gmail.com"))
        assertNotNull(tokenStorage.readEncryptedSession())

        var openedAdmin = false
        val adminProfile = UserProfile(
            id = "admin_uid_001",
            userId = "admin_uid_001",
            displayName = "Sovann Admin",
            email = "sovannloch@gmail.com",
            role = "admin",
            planTier = "premium"
        )
        renderProfile(
            isSignedIn = true,
            isAdmin = true,
            userProfile = adminProfile,
            onOpenAdminPanel = { openedAdmin = true }
        )

        composeRule.onNodeWithTag("admin_panel_entry").assertIsDisplayed().performClick()
        assertTrue(openedAdmin)
    }

    // Case 6: Administrator logs out -> Admin access revoked immediately
    @Test
    fun `case 6 administrator logs out - session and token revoked immediately and access denied`() = runTest {
        sessionManager.issueVerifiedSession(
            uid = "admin_uid_001",
            email = "sovannloch@gmail.com",
            idToken = "firebase_server_jwt_token_value"
        )
        assertTrue(sessionManager.isSessionValid("admin_uid_001", "sovannloch@gmail.com"))

        sessionManager.revokeSession("Administrator signed out")

        assertNull(sessionManager.currentSessionOrNull())
        assertNull(tokenStorage.readEncryptedSession())
        assertEquals(UserRole.USER, sessionManager.currentRole())
        assertFalse(sessionManager.isSessionValid("admin_uid_001", "sovannloch@gmail.com"))
        assertFalse(adminRepository.isCloudAdminActive())

        // API operations fail immediately with 403 after logout
        assertForbidden403(adminRepository.saveServer(sampleServer("srv_after_logout")))

        // UI reflects revoked state cleanly
        renderProfile(isSignedIn = false, isAdmin = false, userProfile = null)
        composeRule.onNodeWithTag("admin_panel_entry").assertDoesNotExist()
        composeRule.onNodeWithTag("profile_lock_admin_btn").assertDoesNotExist()
    }

    private fun assertForbidden403(result: Result<*>) {
        assertTrue("Expected failure result with HTTP 403", result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue("Expected AdminForbiddenException, got $ex", ex is AdminForbiddenException)
        assertEquals(403, (ex as AdminForbiddenException).httpStatusCode)
    }

    private fun sampleServer(id: String) = VpnServerConfig(
        id = id,
        name = "Test Node",
        folderId = "metfone",
        carrierGroup = "Metfone",
        countryCode = "SG",
        host = "198.51.100.5",
        port = 443L,
        protocol = "VLESS",
        transport = "WS",
        security = "TLS",
        uuid = "11111111-1111-1111-1111-111111111111"
    )
}
