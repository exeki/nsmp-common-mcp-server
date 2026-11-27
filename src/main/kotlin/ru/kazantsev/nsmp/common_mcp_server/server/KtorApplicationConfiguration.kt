package ru.kazantsev.nsmp.common_mcp_server.server

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.ServerReady
import io.ktor.server.application.ApplicationStopping
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import kotlinx.coroutines.runBlocking
import ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.impl.GetToolExecutor
import ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.impl.LegacyToolExecutor
import ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.impl.VersionToolExecutor
import org.slf4j.LoggerFactory
import ru.kazantsev.nsmp.common_mcp_server.ConnectorTools
import ru.kazantsev.nsmp.common_mcp_server.ManagedConnector
import ru.kazantsev.nsmp.common_mcp_server.ToolRequestHandler
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import io.ktor.server.application.Application as KtorApplication

private val log = LoggerFactory.getLogger("ru.kazantsev.nsmp.common_mcp_server.KtorApplicationConfigurationKt")

/** Entry point loaded by EngineMain from ktor.application.modules. */
@Suppress("unused")
fun KtorApplication.module() {
    val config = environment.config
    val settings = HttpSettings.from(config)
    val params = ru.kazantsev.nsmp.common_mcp_server.Application.parseConnectorParams(config)
    log.info("NSMP configuration loaded: installation={}", config.property("nsmp.installationId").getString())
    mcpModule(settings) {
        val connector = lazy { ManagedConnector(params) }
        createMcpServer(ConnectorTools { connector.value }) {
            if (connector.isInitialized()) connector.value.close()
        }
    }
}

fun KtorApplication.mcpModule(settings: HttpSettings, serverFactory: () -> Server) {
    log.info("Configuring MCP HTTP endpoint: path=/mcp sessionIdleMinutes={} maxSessions={}", settings.sessionIdleMinutes, settings.maxSessions)
    monitor.subscribe(ServerReady) { log.info("MCP server is ready to accept requests: endpoint=/mcp") }
    monitor.subscribe(ApplicationStopped) { log.info("MCP application stopped") }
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
        exception<Exception> { call, cause ->
            log.error("HTTP request failed: requestId={} errorType={}", call.response.headers["X-Request-Id"], cause.javaClass.simpleName)
            call.respond(HttpStatusCode.InternalServerError)
        }
    }
    val active = ConcurrentHashMap.newKeySet<Server>()
    monitor.subscribe(ApplicationStopping) {
        log.info("Stopping MCP application: activeSessions={}", active.size)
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
    val explicitExecutors = listOf(
        VersionToolExecutor(tools.connectorProvider),
        GetToolExecutor(tools.connectorProvider),
    )
    val migratedNames = explicitExecutors.map { it.name }.toSet()
    val legacyExecutors = tools.list()
        .filter { it["name"] !in migratedNames }
        .map { LegacyToolExecutor(tools, it) }
    ToolRequestHandler(explicitExecutors + legacyExecutors).register(server)
    // A factory creates one Server per HTTP session; release its connector when the SDK closes it.
    server.onConnect {
        server.sessions.values.forEach { session -> session.onClose { onSessionClose() } }
    }
    return server
}