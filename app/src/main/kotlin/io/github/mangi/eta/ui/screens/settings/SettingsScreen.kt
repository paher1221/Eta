package io.github.mangi.eta.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.BuildConfig
import io.github.mangi.eta.R
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.data.model.ReasoningEffort
import io.github.mangi.eta.data.model.StartupConversationMode
import io.github.mangi.eta.data.model.enabledModel
import io.github.mangi.eta.data.provider.BuiltinProviders
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import io.github.mangi.eta.data.update.AppLatestRelease
import io.github.mangi.eta.data.update.AppUpdateChecker
import io.github.mangi.eta.ui.components.DialogActions
import io.github.mangi.eta.ui.components.LanguagePreference
import io.github.mangi.eta.ui.components.ScaffoldPage
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import io.github.mangi.eta.ui.model.AgentModelPickerProjector
import io.github.mangi.eta.ui.navigation.AppRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import androidx.compose.runtime.setValue

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        content()
    }
}

/**
 * 模块配置界面。
 *
 * 开关默认值由 [Prefs.Keys.BOOLEAN_DEFAULTS] 统一定义，写入 App 本地配置。
 */
@Composable
internal fun SettingsScreen(
    context: Context,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
    selectedRoute: AppRoute? = null,
) {
    SettingsPageContent(
        context = context,
        selectedRoute = selectedRoute,
        onNavigate = onNavigate,
        onBack = onBack,
    )
}

@Composable
private fun SettingsPageContent(
    context: Context,
    selectedRoute: AppRoute?,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()

    // 关于组：版本信息与更新检查。结果对话框在列表外渲染，状态需要页面级 owner。
    val appVersionName = BuildConfig.VERSION_NAME
    val appVersionSummary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val openUrl: (String) -> Unit = { url ->
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppLatestRelease?>(null) }
    var retainedUpdate by remember { mutableStateOf<AppLatestRelease?>(null) }
    if (availableUpdate != null) retainedUpdate = availableUpdate
    val checkForUpdate: () -> Unit = {
        if (!checkingUpdate) {
            checkingUpdate = true
            coroutineScope.launch {
                val release = runCatching {
                    withContext(Dispatchers.IO) { AppUpdateChecker.fetchLatest() }
                }.getOrNull()
                checkingUpdate = false
                when {
                    release == null -> Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.ui_update_check_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                    AppUpdateChecker.isNewer(release.version, appVersionName) -> availableUpdate = release
                    else -> Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.ui_update_already_latest),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    // Provider / Model 选中状态展示
    val initialProviders = remember { ProviderRepository.cachedProviders() }
    val initialProviderId = remember { RuntimeConfigRepository.cachedSelectedProviderId() }
    val initialModelId = remember { RuntimeConfigRepository.cachedSelectedModelId() }
    val initialStartupMode = remember {
        RuntimeConfigRepository.cachedStartupConversationMode()
            ?: StartupConversationMode.NEW_CONVERSATION
    }
    val providers by ProviderRepository.providersFlow().collectAsStateWithLifecycle(initialValue = initialProviders)
    val selectedProviderId by RuntimeConfigRepository.selectedProviderIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialProviderId)
    val selectedModelId by RuntimeConfigRepository.selectedModelIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialModelId)
    val startupConversationMode by RuntimeConfigRepository.startupConversationModeFlow()
        .collectAsStateWithLifecycle(initialValue = initialStartupMode)
    val startupConversationModes = StartupConversationMode.entries
    val startupConversationItems = listOf(
        stringResource(R.string.settings_startup_conversation_new),
        stringResource(R.string.settings_startup_conversation_resume),
    )
    val onStartupConversationModeSelect: (Int) -> Unit = { index ->
        startupConversationModes.getOrNull(index)?.let { mode ->
            coroutineScope.launch {
                RuntimeConfigRepository.setStartupConversationMode(mode)
            }
        }
    }
    val selectedProvider = remember(providers, selectedProviderId) {
        providers.find { it.id == selectedProviderId }
    }
    val selectedModel = remember(selectedProvider, selectedModelId) {
        selectedProvider?.models?.find { it.id == selectedModelId }
    }
    val providerSummary = selectedProvider?.let { provider ->
        val providerDisplayName = BuiltinProviders.defaultNameRes(provider.id, provider.name)?.let { stringResource(it) } ?: provider.name
        "$providerDisplayName / ${selectedModel?.displayName ?: stringResource(R.string.settings_model_not_selected)}"
    } ?: stringResource(R.string.settings_not_configured)

    val agentPrefs = remember { Prefs.localAgentPreferences() }
    val pickerState = remember(providers, selectedProviderId, selectedModelId) {
        AgentModelPickerProjector.project(providers, selectedProviderId, selectedModelId)
    }
    val effectivePrimary = remember(providers, pickerState.selectedModel?.id) {
        providers.enabledModel(pickerState.selectedModel?.id)
    }
    val effectiveCapabilities = remember(effectivePrimary) {
        effectivePrimary?.let { (provider, model) ->
            RuntimeConfigRepository.reasoningCapabilities(provider, model)
        }
    }
    val effortOptions = remember(effectiveCapabilities) {
        effectiveCapabilities?.selectableEfforts.orEmpty()
    }
    val providerDefaultLabel = stringResource(R.string.conversation_title_settings_reasoning_provider_default)
    val effortLabels = remember(effortOptions, providerDefaultLabel) {
        effortOptions.map { effort ->
            when (effort) {
                ReasoningEffort.DEFAULT -> providerDefaultLabel
                else -> effort.displayName
            }
        }
    }
    var savedDefaultEffort by remember(agentPrefs) {
        mutableStateOf(Prefs.defaultReasoningEffort(agentPrefs))
    }
    DisposableEffect(agentPrefs) {
        val targetPrefs = agentPrefs ?: return@DisposableEffect onDispose {}
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changedPrefs, key ->
            if (key == Prefs.Keys.AGENT_DEFAULT_REASONING_EFFORT) {
                savedDefaultEffort = Prefs.defaultReasoningEffort(changedPrefs)
            }
        }
        targetPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { targetPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val effectiveSelectedEffort = remember(effectiveCapabilities, savedDefaultEffort) {
        effectiveCapabilities?.normalize(savedDefaultEffort) ?: ReasoningEffort.DEFAULT
    }
    val selectedEffortIndex = remember(effortOptions, effectiveSelectedEffort) {
        effortOptions.indexOf(effectiveSelectedEffort).takeIf { it >= 0 } ?: 0
    }
    val onDefaultEffortSelect: (Int) -> Unit = { index ->
        val chosen = effortOptions.getOrNull(index)
        val targetPrefs = agentPrefs
        if (chosen != null && targetPrefs != null) {
            if (putStringSync(targetPrefs, Prefs.Keys.AGENT_DEFAULT_REASONING_EFFORT, chosen.wireValue)) {
                savedDefaultEffort = chosen
            } else {
                Toast.makeText(
                    context.applicationContext,
                    context.getString(R.string.settings_write_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val defaultEffortTitle = stringResource(R.string.settings_default_reasoning_effort)
    val defaultEffortUnsupported = stringResource(R.string.conversation_title_settings_reasoning_unsupported)
    val defaultEffortEnabled = agentPrefs != null && effortOptions.size > 1

    ScaffoldPage(
        title = stringResource(R.string.ui_set_up_7debf9),
        onBack = onBack,
        overlay = {
            val activeUpdate = availableUpdate ?: retainedUpdate
            GlassDialog(
                show = availableUpdate != null,
                backdrop = currentGlassOverlayBackdrop(),
                title = stringResource(R.string.ui_update_available_title),
                summary = activeUpdate?.let { update ->
                    stringResource(R.string.ui_update_available_message, update.version, appVersionName)
                },
                onDismissRequest = { availableUpdate = null },
                onDismissFinished = { if (availableUpdate == null) retainedUpdate = null },
            ) {
                DialogActions(
                    confirmText = stringResource(R.string.ui_update_go_download),
                    confirmEnabled = activeUpdate != null,
                    onCancel = { availableUpdate = null },
                    onConfirm = {
                        val target = activeUpdate
                        availableUpdate = null
                        if (target != null) openUrl(target.url)
                    },
                )
            }
        },
    ) {
        item(key = "section_agent_title") {
            SmallTitle(stringResource(R.string.settings_llm_providers))
        }
        item(key = "section_agent") {
            SettingsGroupCard {
                ArrowPreference(
                    title = stringResource(R.string.ui_model_provider_e8c7f5),
                    summary = providerSummary,
                    onClick = { onNavigate(AppRoute.ModelProviders) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.ModelProviders),
                )
                if (effortOptions.size > 1) {
                    GlassDropdownPreference(
                        title = defaultEffortTitle,
                        items = effortLabels,
                        selectedIndex = selectedEffortIndex,
                        backdrop = currentGlassOverlayBackdrop(),
                        enabled = defaultEffortEnabled,
                        onSelectedIndexChange = onDefaultEffortSelect,
                    )
                } else {
                    BasicComponent(
                        title = defaultEffortTitle,
                        summary = defaultEffortUnsupported,
                        enabled = false,
                    )
                }
            }
        }

        item(key = "section_conversation_memory_title") {
            SmallTitle(stringResource(R.string.settings_conversation_memory))
        }
        item(key = "section_conversation_memory") {
            SettingsGroupCard {
                GlassDropdownPreference(
                    title = stringResource(R.string.settings_startup_conversation),
                    items = startupConversationItems,
                    selectedIndex = startupConversationModes.indexOf(startupConversationMode).coerceAtLeast(0),
                    backdrop = currentGlassOverlayBackdrop(),
                    onSelectedIndexChange = onStartupConversationModeSelect,
                )
                SwitchPref(
                    context = context,
                    prefs = agentPrefs,
                    title = stringResource(R.string.settings_auto_compaction),
                    summary = stringResource(R.string.settings_auto_compaction_summary),
                    key = Prefs.Keys.AGENT_AUTO_COMPACTION_ENABLED,
                )
                ArrowPreference(
                    title = stringResource(R.string.conversation_title_settings_title),
                    onClick = { onNavigate(AppRoute.ConversationTitleSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.ConversationTitleSettings),
                )
                ArrowPreference(
                    title = stringResource(R.string.ui_memory_b55ff5),
                    onClick = { onNavigate(AppRoute.Memory) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Memory),
                )
            }
        }

        item(key = "section_extensions_title") {
            SmallTitle(stringResource(R.string.settings_extensions))
        }
        item(key = "section_extensions") {
            SettingsGroupCard {
                ArrowPreference(
                    title = stringResource(R.string.route_skills),
                    summary = stringResource(R.string.settings_skills_summary),
                    onClick = { onNavigate(AppRoute.Skills) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Skills),
                )
                ArrowPreference(
                    title = stringResource(R.string.route_mcp_servers),
                    summary = stringResource(R.string.settings_mcp_servers_summary),
                    onClick = { onNavigate(AppRoute.McpServers) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.McpServers),
                )
                ArrowPreference(
                    title = stringResource(R.string.ui_misc_route_subagents),
                    summary = stringResource(R.string.settings_subagents_summary),
                    onClick = { onNavigate(AppRoute.Subagents) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Subagents),
                )
                ArrowPreference(
                    title = stringResource(R.string.conversation_dock_characters),
                    summary = stringResource(R.string.settings_characters_summary),
                    onClick = { onNavigate(AppRoute.Characters) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Characters),
                )
                ArrowPreference(
                    title = stringResource(R.string.route_scheduled_tasks),
                    onClick = { onNavigate(AppRoute.ScheduledTasks) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.ScheduledTasks),
                )
            }
        }

        item(key = "section_tools_title") {
            SmallTitle(stringResource(R.string.ui_tool_a72ef1))
        }
        item(key = "section_tools") {
            SettingsGroupCard {
                ArrowPreference(
                    title = stringResource(R.string.settings_tools_list),
                    onClick = { onNavigate(AppRoute.Tools) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Tools),
                )
                ArrowPreference(
                    title = stringResource(R.string.web_tools_settings_title),
                    onClick = { onNavigate(AppRoute.WebToolsSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.WebToolsSettings),
                )
                ArrowPreference(
                    title = stringResource(R.string.image_gen_settings_title),
                    onClick = { onNavigate(AppRoute.ImageGenSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.ImageGenSettings),
                )
                ArrowPreference(
                    title = stringResource(R.string.ui_linux_tool_environment_314d22),
                    onClick = { onNavigate(AppRoute.LinuxEnvironment) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.LinuxEnvironment),
                )
            }
        }

        item(key = "section_general_title") {
            SmallTitle(stringResource(R.string.settings_general))
        }
        item(key = "section_general") {
            SettingsGroupCard {
                ArrowPreference(
                    title = stringResource(R.string.appearance_title),
                    summary = stringResource(R.string.appearance_summary),
                    onClick = { onNavigate(AppRoute.AppearanceSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.AppearanceSettings),
                )
                LanguagePreference()
                SwitchPref(
                    context = context,
                    prefs = agentPrefs,
                    title = stringResource(R.string.settings_keep_screen_on),
                    key = Prefs.Keys.AGENT_KEEP_SCREEN_ON_ENABLED,
                )
                ArrowPreference(
                    title = stringResource(R.string.data_backup_title),
                    onClick = { onNavigate(AppRoute.DataBackup) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.DataBackup),
                )
            }
        }

        item(key = "section_permissions_title") {
            SmallTitle(stringResource(R.string.settings_permissions_enhancements))
        }
        item(key = "section_permissions") {
            SettingsGroupCard {
                ArrowPreference(
                    title = stringResource(R.string.ui_permission_health_3048bb),
                    onClick = { onNavigate(AppRoute.Permissions) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Permissions),
                )
            }
        }

        item(key = "section_about_title") {
            SmallTitle(stringResource(R.string.ui_about_bed172))
        }
        item(key = "section_about") {
            SettingsGroupCard {
                BasicComponent(
                    title = stringResource(R.string.ui_about_version_title),
                    summary = appVersionSummary,
                )
                ArrowPreference(
                    title = stringResource(R.string.ui_about_update_title),
                    summary = if (checkingUpdate) {
                        stringResource(R.string.ui_about_update_checking)
                    } else {
                        null
                    },
                    enabled = !checkingUpdate,
                    onClick = checkForUpdate,
                )
                ArrowPreference(
                    title = stringResource(R.string.ui_about_feedback_title),
                    onClick = { openUrl("https://github.com/Mangi-11/Eta/issues") },
                )
                ArrowPreference(
                    title = stringResource(R.string.ui_about_github_star_title),
                    summary = stringResource(R.string.ui_about_github_star_hint),
                    onClick = { openUrl("https://github.com/Mangi-11/Eta") },
                )
            }
        }
    }
}

@Composable
private fun SwitchPref(
    context: Context,
    prefs: SharedPreferences?,
    title: String,
    summary: String? = null,
    key: String,
) {
    val enabled = prefs != null
    val default = Prefs.Keys.BOOLEAN_DEFAULTS[key] ?: true
    var checked by remember(prefs, key) {
        mutableStateOf(prefs?.getBoolean(key, default) ?: default)
    }
    DisposableEffect(prefs, key) {
        val targetPrefs = prefs ?: return@DisposableEffect onDispose {}
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changedPrefs, changedKey ->
            if (changedKey == key) {
                checked = changedPrefs.getBoolean(key, default)
            }
        }
        targetPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { targetPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val onToggle: (Boolean) -> Unit = { value ->
        val targetPrefs = prefs
        if (targetPrefs != null) {
            if (putBooleanSync(targetPrefs, key, value)) {
                checked = value
            } else {
                Toast.makeText(
                    context.applicationContext,
                    context.getString(R.string.settings_write_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    SwitchPreference(
        title = title,
        summary = summary,
        checked = checked,
        onCheckedChange = onToggle,
        enabled = enabled,
    )
}

private fun putBooleanSync(
    prefs: SharedPreferences,
    key: String,
    value: Boolean,
): Boolean =
    runCatching { prefs.edit().putBoolean(key, value).commit() }.getOrDefault(false)

private fun putStringSync(
    prefs: SharedPreferences,
    key: String,
    value: String,
): Boolean =
    runCatching { prefs.edit().putString(key, value).commit() }.getOrDefault(false)

internal fun AppRoute?.matchesSettingsEntry(entry: AppRoute): Boolean =
    this?.settingsMasterEntry() == entry

private fun AppRoute.settingsMasterEntry(): AppRoute? = when (this) {
    AppRoute.ModelProviders,
    is AppRoute.ModelProviderDetail,
    is AppRoute.ModelProviderNew,
    is AppRoute.ModelEditor,
    AppRoute.CommunityCatalog,
    is AppRoute.CommunityCatalogProvider,
    -> AppRoute.ModelProviders

    AppRoute.ConversationTitleSettings -> AppRoute.ConversationTitleSettings
    AppRoute.Memory -> AppRoute.Memory
    AppRoute.Skills -> AppRoute.Skills

    AppRoute.McpServers,
    is AppRoute.McpServerDetail,
    AppRoute.McpServerHost,
    AppRoute.McpServerCalls,
    -> AppRoute.McpServers

    AppRoute.Subagents -> AppRoute.Subagents

    AppRoute.Characters,
    is AppRoute.CharacterDetail,
    is AppRoute.CharacterEditor,
    AppRoute.CharacterPersona,
    AppRoute.CharacterSystemPrompt,
    is AppRoute.CharacterMemory,
    -> AppRoute.Characters

    AppRoute.ScheduledTasks,
    is AppRoute.ScheduledTaskDetail,
    is AppRoute.ScheduledTaskEditor,
    -> AppRoute.ScheduledTasks

    AppRoute.Tools -> AppRoute.Tools
    AppRoute.WebToolsSettings -> AppRoute.WebToolsSettings

    AppRoute.ImageGenSettings,
    AppRoute.ImageGenGallery,
    -> AppRoute.ImageGenSettings

    AppRoute.LinuxEnvironment,
    AppRoute.SharedFolders,
    is AppRoute.LinuxFiles,
    -> AppRoute.LinuxEnvironment

    AppRoute.AppearanceSettings -> AppRoute.AppearanceSettings

    AppRoute.DataBackup -> AppRoute.DataBackup
    AppRoute.Permissions -> AppRoute.Permissions

    AppRoute.Home,
    is AppRoute.Browser,
    AppRoute.Terminal,
    AppRoute.Workspace,
    AppRoute.Settings,
    -> null
}
