package ru.kazantsev.nsmp.common_mcp_server

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO as ClientCIO
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.request.header
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.StreamableHttpClientTransport
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import kotlinx.coroutines.runBlocking
import ru.kazantsev.nsmp.common_mcp_server.server.HttpSettings
import ru.kazantsev.nsmp.common_mcp_server.mcpModule

const val TEST_TOKEN = "test-only-token-for-http-transport-123456789"

class RunningMcp(
    settings: HttpSettings = HttpSettings(TEST_TOKEN),
    factory: () -> Server,
) : AutoCloseable {
    private val application = embeddedServer(CIO, host = "127.0.0.1", port = 0) { mcpModule(settings, factory) }.start(wait = false)
    val url = runBlocking { "http://127.0.0.1:${application.engine.resolvedConnectors().single().port}/mcp" }

    suspend fun <T> withClient(block: suspend (Client) -> T): T {
        val http = HttpClient(ClientCIO) { install(SSE) }
        val client = Client(Implementation(name = "http-test", version = "1"))
        val transport = StreamableHttpClientTransport(http, url, requestBuilder = { header("Authorization", "Bearer $TEST_TOKEN") })
        try {
            client.connect(transport)
            return block(client)
        } finally {
            runCatching { transport.terminateSession() }
            client.close()
            http.close()
        }
    }

    override fun close() = application.stop(0, 1000)
}
