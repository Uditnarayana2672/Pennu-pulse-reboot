package app.pennypulse.feature.settings

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.backup.*
import app.pennypulse.core.ui.components.*
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import com.google.android.gms.common.AccountPicker
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import dagger.hilt.android.lifecycle.HiltViewModel
import java.security.SecureRandom
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@HiltViewModel
class BackupViewModel @Inject constructor(
    val coordinator: BackupCoordinator,
    val preferences: BackupPreferences,
    val authorization: GoogleDriveAuthorization,
    val auth: AuthSession,
) : ViewModel()

@Composable
fun RestoreRoute(onBack: () -> Unit, onRestored: () -> Unit, model: BackupViewModel = hiltViewModel()) {
    Column(Modifier.fillMaxSize()) {
        PennyTopBar(stringResource(R.string.restore_title), onBack)
        BackupPanel(model.coordinator, model.preferences, onRestored, model.authorization, model.auth, initiallyRestore = true)
    }
}

// This declaration assembles consent, passphrase and restore states; all persistence stays in the coordinator.
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun BackupPanel(
    coordinator: BackupCoordinator,
    preferences: BackupPreferences,
    onRestored: () -> Unit,
    authorization: GoogleDriveAuthorization = hiltViewModel<BackupViewModel>().authorization,
    auth: AuthSession = hiltViewModel<BackupViewModel>().auth,
    initiallyRestore: Boolean = false,
) {
    val state by preferences.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var panel by rememberSaveable { mutableStateOf(if (initiallyRestore) "restore" else "") }
    // Passphrases stay in memory only. Never put secrets into SavedStateHandle or saved instance state.
    var passphrase by remember { mutableStateOf("") }
    var showRecovery by remember { mutableStateOf(false) }
    var repeated by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var snapshots by remember { mutableStateOf<List<RemoteSnapshot>>(emptyList()) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<RestorePreview?>(null) }
    var enableAfterConsent by rememberSaveable { mutableStateOf(false) }
    // The person asked for automatic backup but it is not on yet (passphrase or Google connection still missing): say so under the switch.
    var wantedOn by rememberSaveable { mutableStateOf(false) }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
                error = describeDriveFailure(context, failure)
            } finally {
                busy = false
            }
        }
    }
    fun consentFinished() {
        preferences.authorizationGranted()
        if (enableAfterConsent && preferences.hasPassphrase()) coordinator.setEnabled(true)
        enableAfterConsent = false
        if (panel == "restore") run { snapshots = coordinator.listSnapshots() }
    }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            try {
                val grant = authorization.parseResult(requireNotNull(result.data))
                require(grant.grantedScopes.contains(GoogleDriveAuthorization.APP_DATA_SCOPE)) { "Drive permission was not granted" }
                consentFinished()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
                error = describeDriveFailure(context, failure)
            }
        } else {
            enableAfterConsent = false
            // Google returns its failure in the result intent: surface that, not a generic "cancelled".
            error = result.data?.let { data ->
                try {
                    authorization.parseResult(data)
                    null
                } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
                    describeDriveFailure(context, failure)
                }
            } ?: context.getString(R.string.drive_cancelled)
        }
    }
    fun connectSelectedAccount() = run {
        val activity = requireNotNull(context.activity()) { "Open this screen in the app" }
        val result = authorization.authorize(activity)
        if (result.hasResolution()) {
            consent.launch(IntentSenderRequest.Builder(requireNotNull(result.pendingIntent)).build())
        } else {
            require(result.grantedScopes.contains(GoogleDriveAuthorization.APP_DATA_SCOPE))
            preferences.authorizationGranted()
            if (enableAfterConsent && preferences.hasPassphrase()) coordinator.setEnabled(true)
            enableAfterConsent = false
            if (panel == "restore") snapshots = coordinator.listSnapshots()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.let { account ->
                scope.launch {
                    coordinator.changeConnection { preferences.connected(account) }
                    connectSelectedAccount()
                }
            }
        } else {
            enableAfterConsent = false
        }
    }
    fun chooseAccountWithPicker() {
        // Changing accounts is an explicit user choice; do not silently reuse another account's consent.
        picker.launch(
            AccountPicker.newChooseAccountIntent(AccountPicker.AccountChooserOptions.Builder().setAllowableAccountsTypes(listOf("com.google")).build()),
        )
    }

    // Turning on Drive backup is one of the three moments the app asks for Google sign-in (PP-D30). The account the person signs in
    // with is also the Drive account, so there is one account prompt, not two. If sign-in is not set up in this build, the old account
    // chooser still works, so Drive backup never depends on the server.
    fun connect() {
        val activity = context.activity() ?: return chooseAccountWithPicker()
        scope.launch {
            val signedIn = auth.state.value as? AuthState.SignedIn
            val result = if (signedIn != null) SignInResult.Done(signedIn) else auth.signIn(activity)
            when {
                result is SignInResult.NotConfigured -> chooseAccountWithPicker()
                result is SignInResult.Done && result.state.accountEmail != null -> {
                    val account = requireNotNull(result.state.accountEmail)
                    if (account != state.connectedAccount) coordinator.changeConnection { preferences.connected(account) }
                    run { connectSelectedAccount() }
                }
                else -> {
                    enableAfterConsent = false
                    error = signInMessage(context, result)
                }
            }
        }
    }

    SettingsSection(stringResource(R.string.backup_title)) {
        SettingsNote(stringResource(if (state.enabled) R.string.backup_on else R.string.backup_off))
        SettingsNote(
            state.connectedAccount?.let { stringResource(if (state.authorized) R.string.backup_connected else R.string.backup_selected, it) }
                ?: stringResource(R.string.backup_unconnected),
        )
        SettingsNote(state.lastSuccess?.let { stringResource(R.string.backup_last, it) } ?: stringResource(R.string.backup_never))
        state.error?.let { SettingsNote(stringResource(R.string.backup_error, it)) }
        Row(Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s13)) {
            BasicText(stringResource(R.string.backup_enabled), style = PennyTheme.type.s135, modifier = Modifier.weight(1f))
            PennySwitch(state.enabled, { enable ->
                if (!busy) {
                    wantedOn = enable
                    if (!enable) {
                        coordinator.setEnabled(false)
                    } else if (!preferences.hasPassphrase()) {
                        enableAfterConsent = true
                        panel = "passphrase"
                    } else {
                        enableAfterConsent = true
                        connect()
                    }
                }
            }, contentDescription = stringResource(R.string.backup_enabled))
        }
        if (wantedOn && !state.enabled) {
            SettingsNote(stringResource(R.string.backup_toggle_waiting))
            error?.let { SettingsNote(it) }
        }
        SettingsNavigation(stringResource(R.string.connect_google), "brand-google", { if (!busy) connect() })
        SettingsNavigation(stringResource(R.string.passphrase), "key", {
            if (!busy) {
                passphrase = ""
                repeated = ""
                panel = "passphrase"
            }
        })
        SettingsNavigation(stringResource(R.string.backup_now), "cloud-upload", {
            when {
                busy -> Unit
                !preferences.hasPassphrase() -> panel = "passphrase"
                !state.authorized -> connect() // nothing to back up to yet: connect first instead of failing
                else -> run { coordinator.backUpNow() }
            }
        })
        SettingsNavigation(stringResource(R.string.restore), "download", {
            panel = "restore"
            run { snapshots = coordinator.listSnapshots() }
        })
        if (!(wantedOn && !state.enabled)) error?.let { SettingsNote(it) }
        if (busy) SettingsNote(stringResource(R.string.working))
    }

    if (panel == "passphrase") {
        BackupSheet({
            if (!busy) {
                panel = ""
                passphrase = ""
                repeated = ""
            }
        }) {
            SheetHeader("key", stringResource(R.string.passphrase), stringResource(R.string.passphrase_warning))
            Column(Modifier.padding(PennyTheme.spacing.s20), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12)) {
                PennyTextField(
                    passphrase,
                    {
                        passphrase = it
                    },
                    contentDescription = stringResource(
                        R.string.passphrase,
                    ),
                    visualTransformation = if (showRecovery) VisualTransformation.None else PasswordVisualTransformation(),
                )
                PennyTextField(repeated, {
                    repeated = it
                }, contentDescription = stringResource(R.string.passphrase_confirm), visualTransformation = PasswordVisualTransformation())
                PennyButton(stringResource(R.string.recovery_phrase), {
                    val bytes = ByteArray(24).also(SecureRandom()::nextBytes)
                    val phrase = bytes.joinToString("") { "%02x".format(it) }.chunked(8).joinToString("-")
                    passphrase = phrase
                    repeated = phrase
                    showRecovery = true
                }, Modifier.fillMaxWidth(), style = ButtonStyle.Secondary)
                error?.let { SettingsNote(it) }
                PennyButton(stringResource(R.string.save), {
                    if (passphrase != repeated) {
                        error = context.getString(R.string.passphrase_mismatch)
                    } else {
                        run {
                            val chars = passphrase.toCharArray()
                            try {
                                preferences.setPassphrase(chars)
                            } finally {
                                chars.fill('\u0000')
                            }
                            passphrase = ""
                            repeated = ""
                            panel = ""
                            if (enableAfterConsent) connect()
                        }
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy && passphrase.length >= 12)
            }
        }
    }
    if (panel == "restore") {
        BackupSheet({
            if (!busy) {
                panel = ""
                passphrase = ""
                selected = null
                preview = null
            }
        }) {
            SheetHeader("download", stringResource(R.string.restore_title), stringResource(R.string.restore_warning))
            Column(Modifier.padding(PennyTheme.spacing.s20), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12)) {
                PennyButton(stringResource(R.string.connect_google), { connect() }, Modifier.fillMaxWidth(), enabled = !busy, style = ButtonStyle.Secondary)
                if (snapshots.isEmpty() && !busy) SettingsNote(stringResource(R.string.restore_empty))
                snapshots.forEach { snapshot ->
                    PennyCard(
                        Modifier.fillMaxWidth().clickable(enabled = !busy) {
                            selected = snapshot.id
                            preview = null
                        },
                    ) {
                        Column(Modifier.padding(PennyTheme.spacing.s12)) {
                            BasicText(snapshot.properties["created"] ?: snapshot.modifiedTime, style = PennyTheme.type.s135)
                            BasicText(snapshot.properties["device"].orEmpty(), style = PennyTheme.type.s105.colored(PennyTheme.colors.mutedDim))
                            if (selected == snapshot.id) BasicText("✓", style = PennyTheme.type.s14)
                        }
                    }
                }
                PennyTextField(passphrase, {
                    passphrase = it
                    preview = null
                }, contentDescription = stringResource(R.string.passphrase), visualTransformation = PasswordVisualTransformation())
                error?.let { SettingsNote(it) }
                preview?.let { p ->
                    BasicText(
                        stringResource(
                            R.string.snapshot_counts,
                            p.manifest.rowCounts["txn"] ?: 0,
                            p.manifest.rowCounts["account"] ?: 0,
                            p.manifest.rowCounts["category"] ?: 0,
                        ),
                        style = PennyTheme.type.s125,
                    )
                    if (p.differentDevice) SettingsNote(stringResource(R.string.different_device))
                    if (p.olderThanLocal) SettingsNote(stringResource(R.string.older_backup))
                    SettingsNote(stringResource(R.string.restore_warning))
                }
                PennyButton(stringResource(if (preview == null) R.string.inspect_backup else R.string.replace_data), {
                    run {
                        val chars = passphrase.toCharArray()
                        try {
                            if (preview == null) {
                                preview = coordinator.preview(requireNotNull(selected), chars)
                            } else {
                                coordinator.restore(requireNotNull(selected), chars, confirmed = true)
                                passphrase = ""
                                panel = ""
                                onRestored()
                            }
                        } finally {
                            chars.fill('\u0000')
                        }
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy && selected != null && passphrase.isNotEmpty())
            }
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

@Composable
private fun BackupSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PennySheet(onDismiss) { content() }
    }
}

/** Why signing in did not work, in words the person can act on; null when they simply closed Google's sheet. */
internal fun signInMessage(context: Context, result: SignInResult): String? = when (result) {
    SignInResult.Cancelled -> null
    SignInResult.Network -> context.getString(R.string.signin_offline)
    is SignInResult.DeviceNotVerified -> context.getString(R.string.signin_device)
    SignInResult.NotConfigured, SignInResult.NoGoogleAccount, is SignInResult.GoogleFailed, is SignInResult.ServerRejected, is SignInResult.Done ->
        context.getString(R.string.signin_failed)
}

/** A Drive or Google sign-in failure in words the person can act on. */
internal fun describeDriveFailure(context: Context, failure: Throwable): String {
    val text = generateSequence(failure) { it.cause }.mapNotNull { it.message }.joinToString(" ")
    return when {
        "UNREGISTERED_ON_API_CONSOLE" in text || (failure as? ApiException)?.statusCode == CommonStatusCodes.DEVELOPER_ERROR ->
            context.getString(R.string.drive_unregistered)
        failure is NeedsDriveConsentException -> context.getString(R.string.drive_needs_connect)
        failure is DriveHttpException && failure.statusCode == HTTP_FORBIDDEN -> context.getString(R.string.drive_forbidden)
        failure is java.io.IOException && failure !is DriveHttpException -> context.getString(R.string.drive_offline)
        else -> failure.message ?: context.getString(R.string.drive_failed)
    }
}

private const val HTTP_FORBIDDEN = 403
