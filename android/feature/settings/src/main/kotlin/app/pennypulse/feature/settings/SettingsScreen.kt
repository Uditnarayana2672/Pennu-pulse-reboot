package app.pennypulse.feature.settings

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.*
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.TourStep
import app.pennypulse.core.ui.components.tourTarget
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.reminder.ReminderPlanner
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.QuoteMode
import app.pennypulse.domain.settings.Preference
import app.pennypulse.domain.settings.Profile
import app.pennypulse.domain.sms.SmsLoggingState
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.domain.voice.VoiceModelView
import java.math.BigDecimal
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onCategories: () -> Unit,
    onAccounts: () -> Unit,
    onReplay: () -> Unit,
    onAppLock: () -> Unit,
    onDeleted: () -> Unit,
    onRestored: () -> Unit,
    onReplayTour: () -> Unit = {},
    onPlans: () -> Unit = {},
    onVoiceModel: () -> Unit = {},
    onLicences: () -> Unit = {},
    onMemory: () -> Unit = {},
    devTools: SettingsDevTools? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
    voiceModel: VoiceModelViewModel = hiltViewModel(),
) {
    val voice by voiceModel.view.collectAsStateWithLifecycle()
    val sms by viewModel.sms.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val failure by viewModel.error.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val afterLog by viewModel.afterLog.collectAsStateWithLifecycle()
    val chatBackground by viewModel.chatBackground.collectAsStateWithLifecycle()
    val questionLog by viewModel.questionLog.collectAsStateWithLifecycle()
    val known by viewModel.known.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val context = LocalContext.current
    val error = failure?.let { settingsErrorText(it, context.resources) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.Deleted -> onDeleted()
                SettingsEvent.Saved -> Unit
                SettingsEvent.ChatsDeleted -> toast.show(context.getString(R.string.chats_deleted))
                is SettingsEvent.Export -> {
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".exports", event.file)
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = if (event.file.extension == "zip") "application/zip" else "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newRawUri("Penny Pulse export", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(share, null))
                }
            }
        }
    }
    profile?.let { p ->
        SettingsScreen(
            p, onBack, onCategories, onAccounts, onReplay, onAppLock, busy, error, viewModel::update, viewModel::salaryDay,
            viewModel::export, viewModel::delete, viewModel::counts, theme = theme, onTheme = viewModel::setTheme, onReplayTour = onReplayTour,
            afterLog = afterLog, onAfterLog = viewModel::setAfterLog,
            penny = PennyAi(
                background = chatBackground,
                onBackground = viewModel::setChatBackground,
                known = known,
                onMemory = onMemory,
                onDeleteChats = viewModel::deleteChats,
                questionLog = questionLog,
                onQuestionLog = viewModel::setQuestionLog,
                voice = voice,
                onVoiceModel = onVoiceModel,
                sms = sms,
                onSms = viewModel::setSms,
            ),
            onLicences = onLicences,
            devTools = devTools,
            accountContent = { AccountPanel(onPlans = onPlans) },
            onReminder = viewModel::setReminder, backupContent = {
                BackupPanel(viewModel.backups, viewModel.preferences, onRestored = onRestored)
            },
        )
    }
}

/** Settings → Penny AI's state and actions, kept together so the screen's parameter list stays readable. */
data class PennyAi(
    val background: ChatBackground = ChatBackground.TRANSLUCENT,
    val onBackground: (ChatBackground) -> Unit = {},
    /** How many things "Things Penny knows about you" lists. */
    val known: Int = 0,
    val onMemory: () -> Unit = {},
    val onDeleteChats: () -> Unit = {},
    val questionLog: Boolean = true,
    val onQuestionLog: (Boolean) -> Unit = {},
    /** The voice model's state for the Voice logging row; null while loading or when there is nothing to offer. */
    val voice: VoiceModelView? = null,
    val onVoiceModel: () -> Unit = {},
    val sms: SmsLoggingState = SmsLoggingState(),
    val onSms: (Boolean) -> Unit = {},
)

// Profile sections and mutually exclusive sheets form one declarative screen; repositories own mutations.
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun SettingsScreen(
    profile: Profile,
    onBack: () -> Unit,
    onCategories: () -> Unit,
    onAccounts: () -> Unit,
    onReplay: () -> Unit,
    onAppLock: () -> Unit,
    busy: Boolean = false,
    error: String? = null,
    onUpdate: (Preference) -> Unit,
    onSalaryDay: (Int) -> Unit,
    onExport: (Boolean) -> Unit,
    onDelete: (String, Boolean) -> Unit,
    counts: suspend () -> DataCounts,
    theme: ThemeId = ThemeId.MIDNIGHT,
    onTheme: (ThemeId) -> Unit = {},
    onReplayTour: () -> Unit = {},
    afterLog: AfterLogPrefs = AfterLogPrefs(),
    onAfterLog: (AfterLogPrefs) -> Unit = {},
    penny: PennyAi = PennyAi(),
    onLicences: () -> Unit = {},
    devTools: SettingsDevTools? = null,
    onReminder: (LocalTime?) -> Unit = {},
    backupContent: @Composable () -> Unit = {},
    accountContent: (@Composable () -> Unit)? = null,
    initialSheet: String? = null,
) {
    var sheet by rememberSaveable { mutableStateOf<String?>(initialSheet) }
    var value by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var removeDrive by rememberSaveable { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var deleteCounts by remember { mutableStateOf(DataCounts(0, 0, 0, 0)) }
    val scope = rememberCoroutineScope()
    fun edit(field: String, initial: String) {
        value = initial
        localError = null
        sheet = field
    }
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            PennyTopBar(stringResource(R.string.settings_title), onBack)
            Column(
                Modifier.weight(
                    1f,
                ).verticalScroll(
                    rememberScrollState(),
                ).padding(start = PennyTheme.spacing.s14, end = PennyTheme.spacing.s14, top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s20),
            ) {
                accountContent?.invoke()
                SettingsSection(stringResource(R.string.appearance), first = accountContent == null) {
                    Column(
                        Modifier.fillMaxWidth().tourTarget(TourStep.THEMES)
                            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s14),
                    ) {
                        BasicText(stringResource(R.string.theme), style = PennyTheme.type.s125)
                        BasicText(
                            stringResource(R.string.theme_note),
                            style = PennyTheme.type.s105.colored(PennyTheme.colors.muted),
                            modifier = Modifier.padding(top = PennyTheme.spacing.s4, bottom = PennyTheme.spacing.s12),
                        )
                        ThemePicker(theme, onTheme)
                    }
                    SettingsNavigation(stringResource(R.string.categories), "category", onCategories)
                    SettingsNavigation(stringResource(R.string.accounts), "wallet", onAccounts)
                    SettingsNavigation(stringResource(R.string.replay), "refresh", onReplay)
                    SettingsNavigation(stringResource(R.string.replay_tour), "help-circle", onReplayTour)
                    SettingsNavigation(stringResource(R.string.app_lock), "lock", onAppLock)
                    SettingsNavigation(stringResource(R.string.licences), "info-circle", onLicences)
                }
                SettingsSection(stringResource(R.string.profile)) {
                    SettingsRow(stringResource(R.string.name), profile.displayName ?: stringResource(R.string.not_set), inputRow = true) {
                        edit("name", profile.displayName.orEmpty())
                    }
                    SettingsRow(stringResource(R.string.income), MoneyFormatter.format(Money(profile.monthlyIncomeMinor ?: 0)), inputRow = true) {
                        edit(
                            "income",
                            BigDecimal.valueOf(
                                profile.monthlyIncomeMinor ?: 0,
                                2,
                            ).toPlainString(),
                        )
                    }
                    val salaryValue = if (profile.monthStartDay == PeriodPlanner.LAST_DAY) {
                        stringResource(R.string.salary_value_last_day)
                    } else {
                        stringResource(R.string.salary_value, profile.monthStartDay)
                    }
                    SettingsRow(stringResource(R.string.salary), salaryValue) { sheet = "salary" }
                    SettingsRow(stringResource(R.string.timezone), profile.timezone)
                    SettingsRow(stringResource(R.string.currency), profile.preferredCurrencyCode)
                }
                SettingsSection(stringResource(R.string.nudge)) {
                    val reminderAt = ReminderPlanner.parse(profile.notifyTimeLocal)
                    SettingsRow(stringResource(R.string.reminder), reminderAt?.let(ReminderPlanner::label) ?: stringResource(R.string.not_set)) {
                        sheet = "reminder"
                    }
                    SettingsRow(stringResource(R.string.quiet_start), profile.quietHoursStartLocal ?: stringResource(R.string.not_set)) {
                        edit(
                            "quiet",
                            profile.quietHoursStartLocal.orEmpty() + " / " + profile.quietHoursEndLocal.orEmpty(),
                        )
                    }
                    Column(Modifier.padding(PennyTheme.spacing.s13)) {
                        FieldLabel(stringResource(R.string.intention))
                        BasicText(
                            profile.implementationIntention.orEmpty(),
                            style = PennyTheme.type.s125,
                            modifier = Modifier.fillMaxWidth().clickable {
                                edit("intention", profile.implementationIntention.orEmpty())
                            },
                        )
                    }
                    SettingsNote(stringResource(R.string.nudge_note))
                }
                // S4-C8: exactly three rows, no new screen.
                SettingsSection(stringResource(R.string.after_log)) {
                    SettingsSwitchRow(stringResource(R.string.after_log_check), afterLog.checkUnusualAmounts) {
                        onAfterLog(afterLog.copy(checkUnusualAmounts = it))
                    }
                    SettingsRow(stringResource(R.string.after_log_quotes), quoteModeLabel(afterLog.quotes)) { sheet = "quotes" }
                    SettingsSwitchRow(stringResource(R.string.after_log_insights), afterLog.insights) { onAfterLog(afterLog.copy(insights = it)) }
                }
                PennyAiSection(penny) { sheet = it }
                devTools?.let { DevToolsSection(it) }
                backupContent()
                FieldLabel(stringResource(R.string.your_data), Modifier.padding(top = PennyTheme.spacing.s20))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                    PennyButton(stringResource(R.string.export_json), {
                        onExport(false)
                    }, Modifier.weight(1f), enabled = !busy, style = ButtonStyle.Secondary, size = ButtonSize.Compact)
                    PennyButton(stringResource(R.string.export_csv), {
                        onExport(true)
                    }, Modifier.weight(1f), enabled = !busy, style = ButtonStyle.Secondary, size = ButtonSize.Compact)
                }
                SettingsNavigation(stringResource(R.string.delete_data), "trash", {
                    scope.launch {
                        deleteCounts = counts()
                        confirm = ""
                        sheet = "delete"
                    }
                })
                if (error != null) SettingsNote(error)
            }
        }
        when (sheet) {
            "salary" -> SalaryDateSheet(profile.monthStartDay, onDismiss = { if (!busy) sheet = null }, onSelect = {
                if (!busy) {
                    onSalaryDay(it)
                    sheet = null
                }
            })
            "reminder" -> ReminderSheet(
                initial = ReminderPlanner.parse(profile.notifyTimeLocal),
                quietStart = ReminderPlanner.parse(profile.quietHoursStartLocal),
                quietEnd = ReminderPlanner.parse(profile.quietHoursEndLocal),
                onSave = {
                    onReminder(it)
                    sheet = null
                },
                onDismiss = { if (!busy) sheet = null },
            )
            "delete" -> DeleteDataSheet(
                deleteCounts, confirm, { confirm = it }, removeDrive, { removeDrive = it }, busy, error,
                onConfirm = { onDelete(confirm, removeDrive) }, onDismiss = { if (!busy) sheet = null },
            )
            "quotes" -> QuoteModeDialog(afterLog.quotes, onDismiss = { sheet = null }) {
                onAfterLog(afterLog.copy(quotes = it))
                sheet = null
            }
            SHEET_CHAT_BACKGROUND -> ChatBackgroundDialog(penny.background, onDismiss = { sheet = null }) {
                penny.onBackground(it)
                sheet = null
            }
            SHEET_SMS -> SmsConsentDialog(onDone = { allowed ->
                if (allowed) penny.onSms(true)
                sheet = null
            })
            SHEET_DELETE_CHATS -> DeleteChatsDialog(onNo = { sheet = null }, onYes = {
                penny.onDeleteChats()
                sheet = null
            })
            null -> Unit
            else -> PennySheet({ if (!busy) sheet = null }) {
                val title = when (sheet) {
                    "name" -> R.string.name
                    "income" -> R.string.income
                    "intention" -> R.string.intention
                    "quiet" -> R.string.quiet_start
                    else -> R.string.reminder
                }
                SheetHeader("pencil", stringResource(title), "")
                Column(Modifier.padding(PennyTheme.spacing.s20), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12)) {
                    PennyTextField(
                        value,
                        { value = it },
                        keyboardType = if (sheet ==
                            "income"
                        ) {
                            KeyboardType.Decimal
                        } else {
                            KeyboardType.Text
                        },
                        contentDescription = stringResource(title),
                    )
                    if (sheet == "quiet") SettingsNote(stringResource(R.string.time_format))
                    (localError ?: error)?.let { SettingsNote(it) }
                    PennyButton(stringResource(R.string.save), {
                        try {
                            val field = sheet
                            val input = value.trim()
                            val income = if (field ==
                                "income"
                            ) {
                                BigDecimal(input).movePointRight(2).longValueExact().also { require(it in 1..Money.MAX_ENTRY.minor) }
                            } else {
                                null
                            }
                            onUpdate(
                                when (field) {
                                    "name" -> Preference.DisplayName(input.ifEmpty { null })
                                    "income" -> Preference.MonthlyIncome(income)
                                    "intention" -> Preference.Intention(input.ifEmpty { null })
                                    "quiet" -> {
                                        val times = input.split('/')
                                        require(times.size == 2)
                                        Preference.QuietHours(times[0].trim().ifEmpty { null }, times[1].trim().ifEmpty { null })
                                    }
                                    else -> Preference.ReminderAt(ReminderPlanner.parse(input))
                                },
                            )
                            sheet = null
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
                            localError = failure.message
                        }
                    }, Modifier.fillMaxWidth(), enabled = !busy)
                }
            }
        }
    }
}

@Composable
fun SettingsSection(title: String, first: Boolean = false, content: @Composable () -> Unit) {
    FieldLabel(title, Modifier.padding(top = if (first) 0.dp else PennyTheme.spacing.s20), bottomSpace = PennyTheme.spacing.s9)
    PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r13) { Column { content() } }
}

@Composable
fun SettingsRow(label: String, value: String, inputRow: Boolean = false, onClick: (() -> Unit)? = null) {
    RowDivider()
    Row(
        Modifier.fillMaxWidth().then(
            if (onClick !=
                null
            ) {
                Modifier.clickable(onClick = onClick)
            } else {
                Modifier
            },
        ).padding(horizontal = PennyTheme.spacing.s13, vertical = if (inputRow) PennyTheme.spacing.s13 else PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(label, style = PennyTheme.type.s125, modifier = Modifier.width(104.dp))
        BasicText(
            value,
            style = PennyTheme.type.s125.colored(
                if (inputRow ||
                    onClick != null
                ) {
                    PennyTheme.colors.ink
                } else {
                    PennyTheme.colors.muted
                },
            ).copy(textAlign = TextAlign.End),
            modifier = Modifier.weight(1f).padding(end = PennyTheme.spacing.s3),
        )
    }
}

/** A settings row with a switch on the right (the comp's `.row` + `.sw`). */
@Composable
fun SettingsSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    RowDivider()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(label, style = PennyTheme.type.s125, modifier = Modifier.weight(1f))
        PennySwitch(checked, onCheckedChange, contentDescription = label)
    }
}

@Composable
private fun quoteModeLabel(mode: QuoteMode): String = stringResource(
    when (mode) {
        QuoteMode.ON -> R.string.after_log_quotes_on
        QuoteMode.ENCOURAGING_ONLY -> R.string.after_log_quotes_encouraging
        QuoteMode.OFF -> R.string.after_log_quotes_off
    },
)

/** Quotes: On, Encouraging only, Off, as a small picker dialog like the account picker; a tap picks and closes. */
@Composable
private fun QuoteModeDialog(current: QuoteMode, onDismiss: () -> Unit, onPick: (QuoteMode) -> Unit) {
    val title = stringResource(R.string.after_log_quotes)
    PennyDialog(title, onDismiss) {
        DialogHeader(title, onDismiss)
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
            QuoteMode.entries.forEach { mode -> PickRow(quoteModeLabel(mode), selected = mode == current, onClick = { onPick(mode) }) {} }
        }
    }
}

@Composable
fun SettingsNavigation(label: String, glyph: String, onClick: () -> Unit) {
    RowDivider()
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 48.dp,
        ).clickable(onClick = onClick).padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        TablerIcon(glyph, size = 17.dp, tint = PennyTheme.colors.muted)
        BasicText(label, style = PennyTheme.type.s125, modifier = Modifier.weight(1f))
        TablerIcon("chevron-right", size = 15.dp, tint = PennyTheme.colors.mutedDim)
    }
}

@Composable
fun SettingsNote(text: String) {
    BasicText(
        text,
        style = PennyTheme.type.s105.colored(PennyTheme.colors.mutedDim),
        modifier = Modifier.padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s10),
    )
}

@Composable
fun DeleteDataSheet(
    counts: DataCounts,
    confirmation: String,
    onConfirmation: (String) -> Unit,
    deleteDrive: Boolean,
    onDeleteDrive: (Boolean) -> Unit,
    busy: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    PennySheet(onDismiss) {
        SheetHeader("trash", stringResource(R.string.settings_delete_title), stringResource(R.string.delete_warning))
        Column(Modifier.padding(PennyTheme.spacing.s20), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12)) {
            PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r11) {
                Column(Modifier.padding(PennyTheme.spacing.s12)) {
                    FieldLabel(stringResource(R.string.will_delete))
                    BasicText(
                        stringResource(R.string.delete_counts, counts.transactions, counts.categories, counts.periods, counts.limits),
                        style = PennyTheme.type.s125,
                    )
                }
            }
            PennyTextField(confirmation, onConfirmation, placeholder = "DELETE", contentDescription = stringResource(R.string.confirm_label))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(R.string.delete_drive), style = PennyTheme.type.s125, modifier = Modifier.weight(1f))
                PennySwitch(deleteDrive, onDeleteDrive, contentDescription = stringResource(R.string.delete_drive))
            }
            error?.let { SettingsNote(it) }
            PennyButton(
                stringResource(if (busy) R.string.working else R.string.confirm_delete),
                onConfirm,
                Modifier.fillMaxWidth(),
                enabled =
                confirmation == "DELETE" && !busy,
                size = ButtonSize.Compact,
            )
            PennyButton(
                stringResource(R.string.keep_data),
                onDismiss,
                Modifier.fillMaxWidth(),
                enabled = !busy,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Compact,
            )
        }
    }
}

@Composable
fun SalaryDateSheet(day: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    PennySheet(onDismiss) {
        Column(Modifier.padding(horizontal = PennyTheme.spacing.s20).padding(bottom = PennyTheme.spacing.s12)) {
            BasicText(stringResource(R.string.salary), style = PennyTheme.type.s15.medium())
            BasicText(
                stringResource(R.string.salary_warning),
                style = PennyTheme.type.s115.colored(PennyTheme.colors.mutedDim).leading(1.45f),
                modifier = Modifier.padding(top = PennyTheme.spacing.s3),
            )
        }
        RowDivider(color = PennyTheme.colors.dividerSoft)
        SalaryDayGrid(
            day,
            onSelect,
            Modifier.padding(horizontal = PennyTheme.spacing.s20)
                .padding(top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s26),
            cellHeight = 40.dp,
        )
    }
}
