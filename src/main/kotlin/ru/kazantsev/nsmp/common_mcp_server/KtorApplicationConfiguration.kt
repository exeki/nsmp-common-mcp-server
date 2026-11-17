package ru.kazantsev.nsmp.common_mcp_server

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationStopping
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import io.ktor.server.application.Application as KtorApplication

/** Entry point loaded by EngineMain from ktor.application.modules. */
@Suppress("unused")
fun KtorApplication.module() {
    val config = environment.config
    val settings = HttpSettings.from(config)
    val params = ru.kazantsev.nsmp.common_mcp_server.Application.parseConnectorParams(config)
    mcpModule(settings) {
        val connector = lazy { ManagedConnector(params) }
        createMcpServer(ConnectorTools { connector.value }) {
            if (connector.isInitialized()) connector.value.close()
        }
    }
}

fun KtorApplication.mcpModule(settings: HttpSettings, serverFactory: () -> Server) {
    val access = createApplicationPlugin("McpAccess") {
        onCall { call ->
            val received = call.request.headers[HttpHeaders.Authorization].orEmpty().toByteArray(Charsets.UTF_8)
            val expected = "Bearer ${settings.token}".toByteArray(Charsets.UTF_8)
            if (!MessageDigest.isEqual(received, expected)) {
                call.response.headers.append(HttpHeaders.WWWAuthenticate, "Bearer realm=\"nsmp-mcp\"")
                call.respond(HttpStatusCode.Unauthorized)
            }
        }
    }
    install(access)
    install(StatusPages) {
        exception<Exception> { call, _ -> call.respond(HttpStatusCode.InternalServerError) }
    }
    val active = ConcurrentHashMap.newKeySet<Server>()
    monitor.subscribe(ApplicationStopping) {
        runBlocking { active.toList().forEach { runCatching { it.close() } } }
        active.clear()
    }
    mcpStreamableHttp(
        path = "/mcp",
        enableDnsRebindingProtection = false,
        sessionIdleTimeout = settings.sessionIdleMinutes.minutes,
        maxSessions = settings.maxSessions,
    ) {
        serverFactory().also { server ->
            active.add(server)
            server.onConnect {
                server.sessions.values.forEach { session ->
                    session.onClose { active.remove(server) }
                }
            }
        }
    }
}

/** Registers connector operations; lifecycle and JSON-RPC are handled by the official SDK. */
fun createMcpServer(tools: ConnectorTools, onSessionClose: () -> Unit = {}): Server {
    val server = Server(
        serverInfo = Implementation(name = "nsmp-common-mcp", version = "0.1.0"),
        options = ServerOptions(capabilities = ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))),
    )
    tools.list().forEach { descriptor ->
        val schema = Json.parseToJsonElement(json.writeValueAsString(descriptor["inputSchema"])).jsonObject
        server.addTool(
            name = descriptor["name"] as String,
            description = descriptor["description"] as String,
            inputSchema = ToolSchema(
                properties = schema["properties"]!!.jsonObject,
                required = tools.tools.single { it.name == descriptor["name"] }.parameters,
            ),
        ) { request ->
            withContext(Dispatchers.IO) {
                try {
                    val result = tools.call(request.name, json.readTree((request.arguments ?: JsonObject(emptyMap())).toString()))
                    @Suppress("UNCHECKED_CAST")
                    val content = result["content"] as List<Map<String, String>>
                    CallToolResult(content = content.map { TextContent(it.getValue("text")) }, isError = result["isError"] as Boolean)
                } catch (_: IllegalArgumentException) {
                    // Serialization exceptions can include argument values, passwords or file contents.
                    CallToolResult(content = listOf(TextContent("Invalid tool arguments; see inputSchema")), isError = true)
                }
            }
        }
    }
    // A factory creates one Server per HTTP session; release its connector when the SDK closes it.
    server.onConnect {
        server.sessions.values.forEach { session -> session.onClose { onSessionClose() } }
    }
    return server
}