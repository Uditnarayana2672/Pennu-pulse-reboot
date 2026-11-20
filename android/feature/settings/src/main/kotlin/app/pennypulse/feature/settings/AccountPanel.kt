package app.pennypulse.feature.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.auth.AccountApi
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.DeleteOutcome
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.auth.signInMessage
import app.pennypulse.core.config.PlansSource
import app.pennypulse.core.ui.components.PennyConfirmDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Account section shows. The plan is only a name and a renewal date to read: nothing here decides what the person may use. */
data class AccountUi(
    val signedIn: Boolean = false,
    val supportId: String? = null,
    /** The plan's key ("free", "pro", "max"), shown through its name. */
    val planKey: String = "free",
    /** On a paid plan right now: Manage subscription is shown. */
    val hasPaidPlan: Boolean = false,
    val renewsOn: LocalDate? = null,
    val plansAvailable: Boolean = false,
    val message: String? = null,
    val confirmingDelete: Boolean = false,
    val busy: Boolean = false,
)

data class AccountActions(
    val onSignIn: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onPlans: () -> Unit = {},
    val onManage: () -> Unit = {},
    val onAskDelete: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onCancelDelete: () -> Unit = {},
)

@HiltViewModel
class AccountViewModel @Inject constructor(private val auth: AuthSession, private val plans: PlansSource, private val api: AccountApi) : ViewModel() {
    private data class Extra(val message: String? = null, val confirming: Boolean = false, val busy: Boolean = false, val reload: Int = 0)

    private val extra = MutableStateFlow(Extra())

    val ui: StateFlow<AccountUi> = combine(auth.state, extra) { state, e ->
        val model = plans.model()
        AccountUi(
            signedIn = state is AuthState.SignedIn,
            supportId = (state as? AuthState.SignedIn)?.supportId,
            planKey = if (state is AuthState.SignedIn) model.yourPlan else "free",
            hasPaidPlan = state is AuthState.SignedIn && model.hasPaidPlan,
            renewsOn = if (state is AuthState.SignedIn) model.renewsOn else null,
            plansAvailable = model.available,
            message = e.message,
            confirmingDelete = e.confirming,
            busy = e.busy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIBE_MS), AccountUi())

    /** The plan can change while the screen is away (a purchase, a renewal): read it again when it comes back. */
    fun reload() {
        extra.value = extra.value.copy(reload = extra.value.reload + 1)
    }

    fun signIn(activity: Activity, text: (SignInResult) -> String?) {
        viewModelScope.launch {
            extra.value = extra.value.copy(message = null, busy = true)
            val result = auth.signIn(activity)
            extra.value = extra.value.copy(message = if (result is SignInResult.Done) null else text(result), busy = false)
        }
    }

    fun signOut() {
        viewModelScope.launch { auth.signOut() } // clears the plan on the phone; local data is never touched
    }

    fun askDelete() {
        extra.value = extra.value.copy(confirming = true, message = null)
    }

    fun cancelDelete() {
        extra.value = extra.value.copy(confirming = false)
    }

    /** [deleted] / [offline] / [failed] are the words for each result; the screen supplies them. */
    fun confirmDelete(deleted: () -> Unit, offline: String, failed: String) {
        viewModelScope.launch {
            extra.value = extra.value.copy(confirming = false, busy = true)
            val message = when (api.deleteAccount()) {
                DeleteOutcome.Deleted -> {
                    deleted()
                    null
                }
                DeleteOutcome.Offline -> offline
                DeleteOutcome.NeedsSignIn, is DeleteOutcome.Failed -> failed
            }
            extra.value = extra.value.copy(message = message, busy = false)
        }
    }

    private companion object {
        const val SUBSCRIBE_MS = 5_000L
    }
}

/** Settings → Account (S6 F3): sign in, Support ID, plan and renewal, Manage subscription, Plans, sign out, delete account. */
@Composable
fun AccountPanel(onPlans: () -> Unit, model: AccountViewModel = hiltViewModel()) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val toast = app.pennypulse.core.ui.components.LocalToast.current
    val deletedText = stringResource(R.string.account_deleted)
    val offline = stringResource(R.string.account_delete_offline)
    val failed = stringResource(R.string.account_delete_failed)
    LaunchedEffect(Unit) { model.reload() }
    AccountSection(
        ui,
        AccountActions(
            onSignIn = { context.findActivity()?.let { model.signIn(it) { result -> signInMessage(context, result) } } },
            onSignOut = model::signOut,
            onPlans = onPlans,
            onManage = { openManageSubscription(context) },
            onAskDelete = model::askDelete,
            onConfirmDelete = { model.confirmDelete({ toast.show(deletedText) }, offline, failed) },
            onCancelDelete = model::cancelDelete,
        ),
    )
}

/** The stateless section, so it can be shot in every theme. */
@Composable
fun AccountSection(ui: AccountUi, actions: AccountActions) {
    SettingsSection(stringResource(R.string.account_title), first = true) {
        if (!ui.signedIn) {
            SettingsNote(stringResource(R.string.account_signed_out_note))
            SettingsNavigation(stringResource(R.string.account_sign_in), "brand-google", { if (!ui.busy) actions.onSignIn() })
        } else {
            SettingsNote(stringResource(R.string.account_signed_in))
            ui.supportId?.let { SettingsNote(stringResource(R.string.account_support_id, it)) }
            val planName = planNameText(ui.planKey)
            SettingsNote(
                ui.renewsOn?.let {
                    stringResource(R.string.account_plan_renews, planName, it.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())))
                }
                    ?: stringResource(R.string.account_plan, planName),
            )
            if (ui.plansAvailable) SettingsNavigation(stringResource(R.string.account_plans), "sparkles", actions.onPlans)
            if (ui.hasPaidPlan) SettingsNavigation(stringResource(R.string.account_manage), "credit-card", actions.onManage)
            SettingsNavigation(stringResource(R.string.account_sign_out), "logout", actions.onSignOut)
            SettingsNavigation(stringResource(R.string.account_delete), "trash", { if (!ui.busy) actions.onAskDelete() })
        }
        ui.message?.let { SettingsNote(it) }
    }
    if (ui.confirmingDelete) {
        PennyConfirmDialog(
            glyph = "trash",
            title = stringResource(R.string.account_delete_title),
            summary = stringResource(R.string.account_delete_summary),
            no = stringResource(R.string.account_delete_no),
            yes = stringResource(R.string.account_delete_yes),
            onNo = actions.onCancelDelete,
            onYes = actions.onConfirmDelete,
        )
    }
}

@Composable
private fun planNameText(key: String): String = when (key) {
    "pro" -> stringResource(app.pennypulse.core.ui.R.string.plan_name_pro)
    "max" -> stringResource(app.pennypulse.core.ui.R.string.plan_name_max)
    else -> stringResource(app.pennypulse.core.ui.R.string.plan_name_free)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun openManageSubscription(context: Context) {
    val uri = Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
