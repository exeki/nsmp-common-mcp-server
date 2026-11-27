package ru.kazantsev.nsmp.common_mcp_server

import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import org.slf4j.LoggerFactory
import ru.kazantsev.nsmp.common_mcp_server.server.tools.InvalidToolArgumentsException
import ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.abst.IToolExecutor

class ToolRequestHandler(executors: List<IToolExecutor>) {
    private val log = LoggerFactory.getLogger(ToolRequestHandler::class.java)
    private val executorsByName = executors.associateBy { it.name }

    init {
        require(executorsByName.size == executors.size) { "Tool names must be unique" }
    }

    fun register(server: Server) {
        executorsByName.values.forEach { it.register(server, this) }
    }

    suspend fun handle(request: CallToolRequest): CallToolResult {
        val executor = executorsByName[request.name] ?: return error("Unknown tool")
        log.info("MCP method called: {}", executor.name)
        return withContext(Dispatchers.IO) {
            try {
                executor.execute(request.arguments ?: JsonObject(emptyMap()))
            } catch (e: CancellationException) {
                throw e
            } catch (_: InvalidToolArgumentsException) {
                error("Invalid tool arguments; see inputSchema")
            } catch (_: Exception) {
                // Connector/serialization exceptions may contain credentials and request data.
                error("Connector operation failed")
            }
        }
    }

    private fun error(message: String) = CallToolResult(
        content = listOf(TextContent(message)),
        isError = true,
    )
}
