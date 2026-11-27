package ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.abst

import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult;
import kotlinx.serialization.json.JsonObject;
import ru.kazantsev.nsmp.common_mcp_server.server.tools.ToolInfo;

interface IToolExecutor {



    fun getToolInfo() :ToolInfo

    suspend fun execute(arguments:JsonObject):CallToolResult

}