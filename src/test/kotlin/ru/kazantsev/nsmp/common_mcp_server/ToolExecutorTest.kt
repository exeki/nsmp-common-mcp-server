package ru.kazantsev.nsmp.common_mcp_server

import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import ru.kazantsev.nsmp.basic_api_connector.Connector
import ru.kazantsev.nsmp.basic_api_connector.ConnectorParams
import ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.impl.GetToolExecutor
import ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.impl.VersionToolExecutor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.*

class ToolExecutorTest {
    private class TestConnector : Connector(ConnectorParams("test", "https", "example.test", "private-key", false)), AutoCloseable {
        val versionCalls = AtomicInteger()
        val getCalls = AtomicInteger()
        val lastUuid = AtomicReference<String>()
        val failVersion = AtomicBoolean()

        override fun version(): String {
            versionCalls.incrementAndGet()
            if (failVersion.get()) throw IllegalStateException("private-key private-body")
            return "test-version"
        }

        override fun get(objectUuid: String): HashMap<String, Any> {
            getCalls.incrementAndGet()
            lastUuid.set(objectUuid)
            return hashMapOf("UUID" to objectUuid, "attributes" to mapOf("title" to "Test"), "count" to 2)
        }

        override fun close() = client.close()
    }

    private fun explicitServer(connector: Connector) = Server(
        serverInfo = Implementation(name = "executor-test", version = "1"),
        options = ServerOptions(capabilities = ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))),
    ).also { server ->
        // This server has no ConnectorTools or reflection catalog at all.
        ToolRequestHandler(listOf(VersionToolExecutor { connector }, GetToolExecutor { connector })).register(server)
    }

    private fun text(result: CallToolResult) = (result.content.single() as TextContent).text

    @Test fun `executors register independently and call typed connector methods through HTTP`() = runBlocking {
        withTimeout(30_000) {
            TestConnector().use { connector ->
                RunningMcp { explicitServer(connector) }.use { server ->
                    server.withClient { client ->
                        val tools = client.listTools().tools
                        assertEquals(setOf("version", "get__String"), tools.map { it.name }.toSet())
                        assertEquals(listOf("objectUuid"), tools.single { it.name == "get__String" }.inputSchema.required)
                        val version = client.callTool("version", emptyMap())
                        assertFalse(version.isError == true)
                        assertEquals("test-version", json.readTree(text(version)).asText())
                        assertEquals(1, connector.versionCalls.get())

                        val get = client.callTool("get__String", mapOf("objectUuid" to JsonPrimitive("serviceCall\$123")))
                        assertFalse(get.isError == true)
                        assertEquals("serviceCall\$123", connector.lastUuid.get())
                        assertEquals(1, connector.getCalls.get())
                        val data = json.readTree(text(get))
                        assertEquals("serviceCall\$123", data["UUID"].asText())
                        assertEquals("Test", data["attributes"]["title"].asText())
                        assertEquals(2, data["count"].asInt())
                    }
                }
            }
        }
    }

    @Test fun `handler rejects invalid arguments before connector and hides backend exception data`() = runBlocking {
        withTimeout(30_000) {
            TestConnector().use { connector ->
                RunningMcp { explicitServer(connector) }.use { server ->
                    server.withClient { client ->
                        val invalidArguments = listOf(
                            emptyMap(),
                            mapOf("objectUuid" to JsonPrimitive(123)),
                            mapOf("objectUuid" to JsonPrimitive("   ")),
                            mapOf("objectUuid" to JsonPrimitive("object\$1"), "unexpected" to JsonPrimitive("private-body")),
                        )
                        for (arguments in invalidArguments) {
                            val result = client.callTool("get__String", arguments)
                            assertTrue(result.isError == true)
                            assertEquals("Invalid tool arguments; see inputSchema", text(result))
                        }
                        val versionArguments = client.callTool("version", mapOf("unexpected" to JsonPrimitive("private-body")))
                        assertTrue(versionArguments.isError == true)
                        assertEquals(0, connector.versionCalls.get())
                        assertEquals(0, connector.getCalls.get())

                        connector.failVersion.set(true)
                        val failure = client.callTool("version", emptyMap())
                        assertTrue(failure.isError == true)
                        assertEquals("Connector operation failed", text(failure))
                        assertFalse(text(failure).contains("private-key"))
                        assertFalse(text(failure).contains("private-body"))
                    }
                }
            }
        }
    }
}
