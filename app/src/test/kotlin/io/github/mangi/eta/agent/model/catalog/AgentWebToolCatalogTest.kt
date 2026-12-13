package io.github.mangi.eta.agent.model.catalog

import io.github.mangi.eta.agent.tool.AgentToolRequirements
import io.github.mangi.eta.agent.tool.ToolSystemAccess
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentWebToolCatalogTest {
    @Test
    fun publicWebToolsAreRegisteredWithoutExtraAuthorization() {
        listOf("web_search", "fetch_url").forEach { name ->
            val requirement = requireNotNull(AgentToolRequirements.find(name))
            assertTrue(requirement.systemAccess == ToolSystemAccess.NONE)
            assertTrue(!requirement.gui)
        }
    }

}
