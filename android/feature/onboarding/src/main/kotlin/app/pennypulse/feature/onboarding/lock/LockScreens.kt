package app.pennypulse.feature.onboarding.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyChip
import app.pennypulse.core.ui.components.PennySwitch
import app.pennypulse.core.ui.components.PennyTopBar
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.feature.onboarding.R
import kotlinx.coroutines.delay

@Composable
private fun messageText(m: PinMessage): String? = when (m) {
    PinMessage.None -> null
    is PinMessage.Wrong -> if (m.triesLeft <=
        1
    ) {
        stringResource(R.string.lock_wrong_pin_last)
    } else {
        stringResource(R.string.lock_wrong_pin, m.triesLeft)
    }
    is PinMessage.Paused -> stringResource(R.string.lock_paused, m.seconds)
    PinMessage.Mismatch -> stringResource(R.string.lock_mismatch)
}

/** Stateless PIN screen shared by unlock and set-PIN, so one set of screenshots covers both. */
@Composable
fun PinScreenContent(
    title: String,
    subtitle: String?,
    state: PinEntryState,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onSubmit: () -> Unit,
    showLogo: Boolean,
    biometric: (@Composable () -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = PennyTheme.spacing.s24),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (onBack != null) {
            Box(Modifier.fillMaxWidth()) {
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) { TablerIcon("arrow-left", size = 18.dp, contentDescription = stringResource(R.string.back)) }
            }
        }
        Spacer(Modifier.weight(0.8f))
        if (showLogo) {
            // The comp's wordmark: 26sp medium in the heading face over an 11sp tracked tagline.
            BasicText(
                stringResource(R.string.lock_wordmark),
                style = PennyTheme.type.s26.medium().heading(PennyTheme.type.headingFamily).copy(letterSpacing = (-0.02).em, textAlign = TextAlign.Center),
            )
            BasicText(
                stringResource(R.string.lock_tagline).uppercase(java.util.Locale.ROOT),
                style = PennyTheme.type.s11.copy(letterSpacing = 0.14.em).colored(c.muted),
                modifier = Modifier.padding(top = PennyTheme.spacing.s7),
            )
        }
        BasicText(
            if (showLogo) stringResource(R.string.lock_unlock_hint) else title,
            style = if (showLogo) PennyTheme.type.s125.colored(c.muted) else PennyTheme.type.s20.medium(),
            modifier = Modifier.padding(top = if (showLogo) PennyTheme.spacing.s26 else PennyTheme.spacing.s18),
        )
        BasicText(
            messageText(state.message) ?: subtitle.orEmpty(),
            style = PennyTheme.type.s125.colored(if (state.message == PinMessage.None) c.mutedDim else c.ink).leading(1.45f).copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = PennyTheme.spacing.s8).height(36.dp),
        )
        PinDots(state.digits.length, Modifier.padding(top = PennyTheme.spacing.s12, bottom = PennyTheme.spacing.s22))
        Spacer(Modifier.weight(0.4f))
        PinPad(onDigit, onDelete, onSubmit, state.canSubmit, stringResource(R.string.lock_delete_digit), leading = biometric)
        Spacer(Modifier.height(PennyTheme.spacing.s26))
    }
}

/** Shown on cold start and on foreground return after the timeout (S-ON-8). Biometric first, PIN as the fallback. */
@Composable
fun LockScreen(onUnlocked: () -> Unit, viewModel: LockViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricReady = settings.biometricEnabled && activity != null && BiometricGate.isAvailable(context)
    val promptTitle = stringResource(R.string.lock_biometric)
    val promptCancel = stringResource(R.string.lock_title)

    LaunchedEffect(viewModel) { viewModel.unlockedEvents.collect { onUnlocked() } }
    LaunchedEffect(state.message) {
        while (state.message is PinMessage.Paused) {
            delay(1_000)
            viewModel.tick()
        }
    }
    LaunchedEffect(biometricReady) {
        if (biometricReady) BiometricGate.prompt(activity!!, promptTitle, promptCancel, onSuccess = viewModel::biometricSucceeded)
    }
    PinScreenContent(
        title = stringResource(R.string.lock_title),
        subtitle = null,
        state = state,
        onDigit = viewModel::digit,
        onDelete = viewModel::delete,
        onSubmit = viewModel::submit,
        showLogo = true,
        biometric = if (biometricReady) {
            {
                Column(
                    Modifier.clickable(role = Role.Button) {
                        BiometricGate.prompt(activity!!, promptTitle, promptCancel, onSuccess = viewModel::biometricSucceeded)
                    }.padding(PennyTheme.spacing.s8),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TablerIcon(
                        "fingerprint",
                        size = 26.dp,
                        tint = PennyTheme.colors.muted,
                        contentDescription = stringResource(R.string.lock_biometric),
                    )
                }
            }
        } else {
            null
        },
    )
}

/** Choose a PIN, then enter it again. When changing it, the current PIN comes first. Back cancels without changing anything. */
@Composable
fun SetPinScreen(onDone: (changed: Boolean) -> Unit, onCancel: () -> Unit, viewModel: SetPinViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val stage by viewModel.stage.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.doneEvents.collect { onDone(viewModel.changing) } }
    PinScreenContent(
        title = when (stage) {
            PinStage.CURRENT -> stringResource(R.string.lock_current_title)
            PinStage.NEW -> stringResource(if (viewModel.changing) R.string.lock_new_title else R.string.lock_set_title)
            PinStage.CONFIRM -> stringResource(R.string.lock_confirm_title)
        },
        subtitle = stringResource(if (stage == PinStage.CURRENT) R.string.lock_current_hint else R.string.lock_set_hint),
        state = state,
        onDigit = viewModel::digit,
        onDelete = viewModel::delete,
        onSubmit = viewModel::submit,
        showLogo = false,
        onBack = onCancel,
    )
}

/** App-lock controls (S-SE-9): enable / change PIN, biometric, auto-lock delay, hide in recents. Hosted by Settings from Prompt 3. */
@Composable
fun AppLockSettingsRoute(
    onBack: () -> Unit,
    onSetPin: () -> Unit,
    onChangePin: () -> Unit = onSetPin,
    viewModel: AppLockSettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    AppLockSettingsContent(
        settings = settings,
        biometricAvailable = BiometricGate.isAvailable(context),
        onBack = onBack,
        onToggleLock = { on -> if (on) onSetPin() else viewModel.disable() },
        onChangePin = onChangePin,
        onBiometric = viewModel::setBiometric,
        onDelay = viewModel::setDelay,
        onHideInRecents = viewModel::setHideInRecents,
    )
}

@Composable
fun AppLockSettingsContent(
    settings: AppLockSettings,
    biometricAvailable: Boolean,
    onBack: () -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onChangePin: () -> Unit,
    onBiometric: (Boolean) -> Unit,
    onDelay: (AutoLockDelay) -> Unit,
    onHideInRecents: (Boolean) -> Unit,
) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxSize().background(c.bg)) {
        PennyTopBar(stringResource(R.string.lock_settings_title), onBack)
        Column(
            Modifier.verticalScroll(
                rememberScrollState(),
            ).padding(horizontal = PennyTheme.spacing.screen).padding(bottom = PennyTheme.spacing.s24),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
        ) {
            PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r14) {
                Column {
                    SettingRow(
                        stringResource(R.string.lock_settings_enable),
                        stringResource(R.string.lock_settings_enable_note),
                        settings.enabled,
                        onToggleLock,
                    )
                    if (settings.enabled) {
                        RowDivider()
                        Row(
                            Modifier.fillMaxWidth().clickable(
                                role = Role.Button,
                                onClick = onChangePin,
                            ).padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s14),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                stringResource(R.string.lock_settings_change),
                                style = PennyTheme.type.s14,
                                modifier = Modifier.weight(1f),
                            )
                            TablerIcon("chevron-right", size = 15.dp, tint = c.mutedDim)
                        }
                    }
                }
            }
            if (settings.enabled) {
                if (biometricAvailable) {
                    PennyCard(Modifier.fillMaxWidth()) {
                        SettingRow(
                            stringResource(R.string.lock_settings_biometric),
                            stringResource(R.string.lock_settings_biometric_note),
                            settings.biometricEnabled,
                            onBiometric,
                        )
                    }
                }
                PennyCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12)) {
                        BasicText(stringResource(R.string.lock_settings_delay), style = PennyTheme.type.s14)
                        Row(
                            Modifier.padding(top = PennyTheme.spacing.s4),
                            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                        ) {
                            AutoLockDelay.entries.forEach { d ->
                                PennyChip(delayLabel(d), selected = settings.delay == d, onClick = { onDelay(d) })
                            }
                        }
                    }
                }
                PennyCard(Modifier.fillMaxWidth()) {
                    SettingRow(
                        stringResource(R.string.lock_settings_recents),
                        stringResource(R.string.lock_settings_recents_note),
                        settings.hideInRecents,
                        onHideInRecents,
                    )
                }
            }
        }
    }
}

private fun delayLabel(d: AutoLockDelay) = when (d) {
    AutoLockDelay.Immediately -> "Now"
    AutoLockDelay.After30Seconds -> "30 s"
    AutoLockDelay.After1Minute -> "1 min"
    AutoLockDelay.After5Minutes -> "5 min"
}

@Composable
private fun SettingRow(title: String, note: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(
            start = PennyTheme.spacing.s13,
            end = PennyTheme.spacing.s6,
            top = PennyTheme.spacing.s6,
            bottom = PennyTheme.spacing.s6,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = PennyTheme.spacing.s6)) {
            BasicText(title, style = PennyTheme.type.s14)
            BasicText(
                note,
                style = PennyTheme.type.s115.colored(PennyTheme.colors.mutedDim).leading(1.4f),
                modifier = Modifier.padding(top = PennyTheme.spacing.s3),
            )
        }
        PennySwitch(checked, onChange, contentDescription = title)
    }
}
