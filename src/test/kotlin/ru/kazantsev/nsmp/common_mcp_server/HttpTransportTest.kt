package ru.kazantsev.nsmp.common_mcp_server

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import io.modelcontextprotocol.kotlin.sdk.types.TextContent

import ru.kazantsev.nsmp.basic_api_connector.Connector
import ru.kazantsev.nsmp.basic_api_connector.ConnectorParams
import ru.kazantsev.nsmp.common_mcp_server.server.HttpSettings
import ru.kazantsev.nsmp.common_mcp_server.server.createMcpServer
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.*
import kotlin.text.get

class HttpTransportTest {
    @Test fun `official client lists and calls tools over HTTP in independent sessions`() = runBlocking {
        withTimeout(30_000) {
            val opened = AtomicInteger()
            val closed = AtomicInteger()
            RunningMcp {
                opened.incrementAndGet()
                val connector = object : Connector(ConnectorParams("test", "https", "example.test", "test-key", false)), AutoCloseable {
                    override fun version(): String = "test-version"
                    override fun get(objectUuid: String): HashMap<String, Any> = hashMapOf("UUID" to objectUuid)
                    override fun close() = client.close()
                }
                createMcpServer(ConnectorTools { connector }) { connector.close(); closed.incrementAndGet() }
            }.use { server ->
                coroutineScope {
                    val clients = (1..2).map {
                        async {
                            server.withClient { client ->
                                assertEquals(43, client.listTools().tools.size)
                                val result = client.callTool("getHost", emptyMap())
                                assertFalse(result.isError == true)
                                assertEquals("example.test", json.readTree((result.content.single() as TextContent).text).asText())
                                val version = client.callTool("version", emptyMap())
                                assertFalse(version.isError == true)
                                assertEquals("test-version", json.readTree((version.content.single() as TextContent).text).asText())
                                val get = client.callTool("get__String", mapOf("objectUuid" to JsonPrimitive("object-123")))
                                assertFalse(get.isError == true)
                                assertEquals("object-123", json.readTree((get.content.single() as TextContent).text)["UUID"].asText())
                                val invalid = client.callTool("create", mapOf("metaClassCode" to JsonPrimitive(7)))
                                assertTrue(invalid.isError == true)
                            }
                        }
                    }
                    clients.forEach { it.await() }
                }
                assertEquals(2, opened.get())
                assertEquals(2, closed.get())
            }
        }
    }

    @Test fun `HTTP authenticates requests without Host or Origin restrictions`() {
        var factories = 0
        val settings = HttpSettings(TEST_TOKEN)
        RunningMcp(settings) { factories++; createMcpServer(ConnectorTools { error("Must not connect") }) }.use { server ->
            HttpClient.newHttpClient().use { http ->
                fun send(method: String = "POST", body: String = "{}", token: String? = TEST_TOKEN, headers: Map<String, String> = emptyMap()): HttpResponse<String> {
                    val builder = HttpRequest.newBuilder(URI(server.url.replace("127.0.0.1", "localhost")))
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json, text/event-stream")
                    if (token != null) builder.header("Authorization", "Bearer $token")
                    headers.forEach { (key, value) -> builder.header(key, value) }
                    return http.send(builder.method(method, HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString())
                }
                val initialize = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25","capabilities":{},"clientInfo":{"name":"test","version":"1"}}}"""
                assertEquals(401, send(body = initialize, token = null).statusCode())
                assertEquals(401, send(body = initialize, token = "incorrect").statusCode())
                assertEquals(0, factories)
                val initialized = send(body = initialize, headers = mapOf("Origin" to "https://any-client.example.org"))
                assertEquals(200, initialized.statusCode())
                assertFalse(initialized.headers().firstValue("Access-Control-Allow-Origin").isPresent)
                val id = initialized.headers().firstValue("Mcp-Session-Id").orElseThrow()
                val session = mapOf("Mcp-Session-Id" to id, "Mcp-Protocol-Version" to "2025-11-25")
                assertEquals(202, send(body = """{"jsonrpc":"2.0","method":"notifications/initialized"}""", headers = session).statusCode())
                val list = send(body = """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""", headers = session)
                assertEquals(43, json.readTree(list.body())["result"]["tools"].size())
                assertEquals(401, send(method = "DELETE", headers = session, token = null).statusCode())
                assertEquals(200, send(method = "DELETE", headers = session).statusCode())
                assertEquals(404, send(headers = session).statusCode())
            }
        }
    }
}

