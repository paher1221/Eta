package io.github.mangi.eta.agent.runtime

import io.github.mangi.eta.core.AgentLogger
import io.github.mangi.eta.agent.runtime.ipc.AgentRuntimeWire

/**
 * 把外部入口从前台工具的真实操作对象中隔离开。
 *
 * 定制版：无障碍与语音入口能力已移除，守卫始终不激活，仅保留类型占位以维持运行时管线。
 */
internal class EntrySurfaceGuard private constructor() {
    val wasTriggered: Boolean
        get() = false

    fun dismissOnce(): Boolean = true

    fun consumeScreenshotExcludedPackages(): Set<String> = emptySet()

    companion object {
        fun from(
            handoff: AgentRuntimeWire.EntryHandoff?,
            logger: AgentLogger,
        ): EntrySurfaceGuard? = null
    }
}
