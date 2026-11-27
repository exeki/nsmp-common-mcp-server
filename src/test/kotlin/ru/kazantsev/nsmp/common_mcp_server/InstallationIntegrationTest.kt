package ru.kazantsev.nsmp.common_mcp_server

import org.junit.jupiter.api.Tag
import ru.kazantsev.nsmp.basic_api_connector.Connector
import ru.kazantsev.nsmp.basic_api_connector.ConnectorParams
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import ru.kazantsev.nsmp.common_mcp_server.server.createMcpServer
import kotlin.test.*

@Tag("integration")
class InstallationIntegrationTest {
    @Test fun `EXEKI1 responds through SDK client and HTTP transport`() = runBlocking {
        withTimeout(60_000) {
            val id = System.getenv("NSMP_TEST_INSTALLATION_ID") ?: "EXEKI1"
            val configPath = System.getenv("NSMP_CONFIG_PATH")
            val params = if (configPath == null) ConnectorParams.byConfigFile(id)
                else ConnectorParams.byConfigFileInPath(id, configPath)
            RunningMcp {
                val connector = lazy {
                    object : Connector(params), AutoCloseable { override fun close() = client.close() }
                }
                createMcpServer(ConnectorTools { connector.value }) {
                    if (connector.isInitialized()) connector.value.close()
                }
            }.use { server ->
                server.withClient { client ->
                    assertEquals(43, client.listTools().tools.size)
                    val result = client.callTool("version", emptyMap())
                    assertFalse(result.isError == true, "Installation version request failed")
                    val version = json.readTree((result.content.single() as TextContent).text)
                    assertTrue(version.isTextual && version.asText().isNotBlank(), "Expected non-empty installation version")
                }
            }
        }
    }
}

