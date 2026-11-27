package ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.impl

import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.slf4j.LoggerFactory
import ru.kazantsev.nsmp.common_mcp_server.ConnectorTools
import ru.kazantsev.nsmp.common_mcp_server.json
import ru.kazantsev.nsmp.common_mcp_server.server.tools.InvalidToolArgumentsException
import ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.abst.IToolExecutor

/** Keeps tools available while their explicit executors are being migrated. */
class LegacyToolExecutor(
    private val tools: ConnectorTools,
    descriptor: Map<String, Any>,
) : IToolExecutor {
    private val log = LoggerFactory.getLogger(LegacyToolExecutor::class.java)
    override val name = descriptor["name"] as String
    override val description = descriptor["description"] as String
    override val inputSchema: ToolSchema

    init {
        val schema = Json.parseToJsonElement(json.writeValueAsString(descriptor["inputSchema"])).jsonObject
        inputSchema = ToolSchema(
            properties = schema.getValue("properties").jsonObject,
            required = tools.tools.single { it.name == name }.parameters,
        )
    }

    override suspend fun execute(arguments: JsonObject): CallToolResult {
        val result = try {
            tools.call(name, json.readTree(arguments.toString()))
        } catch (_: IllegalArgumentException) {
            throw InvalidToolArgumentsException()
        }
        @Suppress("UNCHECKED_CAST")
        val content = result["content"] as List<Map<String, String>>
        return CallToolResult(
            content = content.map { TextContent(it.getValue("text")) },
            isError = result["isError"] as Boolean,
        )
    }
}
