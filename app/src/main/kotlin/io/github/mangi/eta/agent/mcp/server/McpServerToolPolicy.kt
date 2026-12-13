package io.github.mangi.eta.agent.mcp.server

import io.github.mangi.eta.agent.model.catalog.AgentFileToolCatalog
import io.github.mangi.eta.agent.model.catalog.AgentTerminalToolCatalog
import org.json.JSONObject

/** Eta MCP 服务对外开放的能力分级；默认值即设置页首次展示的状态。 */
internal enum class McpExposureTier(val wireValue: String, val defaultEnabled: Boolean, val requiresConfirmation: Boolean) {
    BASIC("basic", defaultEnabled = true, requiresConfirmation = false),
    DEVICE_CONTROL("device_control", defaultEnabled = true, requiresConfirmation = false),
    SCREEN("screen", defaultEnabled = false, requiresConfirmation = false),
    PERSONAL("personal", defaultEnabled = false, requiresConfirmation = true),
    CREDENTIALS("credentials", defaultEnabled = false, requiresConfirmation = true),
    SYSTEM_MODIFY("system_modify", defaultEnabled = false, requiresConfirmation = true),
    TERMINAL("terminal", defaultEnabled = false, requiresConfirmation = false),
    WEB("web", defaultEnabled = false, requiresConfirmation = false);

    companion object {
        val defaults: Set<McpExposureTier> = entries.filterTo(linkedSetOf()) { it.defaultEnabled }

        fun fromWireValue(value: String): McpExposureTier? = entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * 本地工具到对外分级的唯一映射。未登记的工具（记忆、Skills、Subagent、定时任务、生图、远程 MCP 等）
 * 一律不对外：新增工具必须在这里显式归类后才会出现在 Eta MCP 服务中。
 */
internal object McpServerToolPolicy {
    private val tiers: Map<String, McpExposureTier> = buildMap {
        fun assign(tier: McpExposureTier, names: Iterable<String>) = names.forEach { name ->
            check(put(name, tier) == null) { "Duplicate MCP exposure tier: $name" }
        }
        assign(
            McpExposureTier.SCREEN,
            listOf("set_clipboard"),
        )
        assign(McpExposureTier.TERMINAL, AgentTerminalToolCatalog.names + AgentFileToolCatalog.names + "read_image")
        assign(McpExposureTier.WEB, listOf("web_search", "fetch_url", "browser_use"))
        assign(McpExposureTier.PERSONAL, listOf("get_clipboard"))
    }

    val classifiedToolNames: Set<String>
        get() = tiers.keys

    fun tierOf(toolName: String): McpExposureTier? = tiers[toolName]

    fun tiersOf(toolName: String): Set<McpExposureTier> =
        tiers[toolName]?.let { setOf(it) } ?: emptySet()

    fun tierOf(toolName: String, arguments: JSONObject): McpExposureTier? = tiers[toolName]
}
