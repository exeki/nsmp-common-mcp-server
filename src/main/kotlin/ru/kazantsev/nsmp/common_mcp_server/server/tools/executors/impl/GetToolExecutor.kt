package ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.impl

import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import ru.kazantsev.nsmp.basic_api_connector.Connector
import ru.kazantsev.nsmp.common_mcp_server.server.tools.ToolInfo
import ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.abst.AConnectorToolExecutor

class GetToolExecutor(connector: () -> Connector) : AConnectorToolExecutor(connector) {

        @Serializable
        data class Arguments(val objectUuid: String)

    override fun getToolInfo(): ToolInfo {
        return ToolInfo(
            name = "get",
            description = "Получить объект по UUID",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    put("objectUuid", buildJsonObject {
                        put("type", "string")
                        put("description", "UUID объекта NSMP")
                    })
                },
                required = listOf("objectUuid"),
            )
        )
    }

    override suspend fun execute(arguments: JsonObject): CallToolResult {
        arguments.
        this.connector().get()
    }
}
