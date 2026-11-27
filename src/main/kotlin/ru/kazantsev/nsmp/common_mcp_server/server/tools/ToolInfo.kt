package ru.kazantsev.nsmp.common_mcp_server.server.tools

import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema

class ToolInfo (
    val name : String,
    val description : String,
    val inputSchema : ToolSchema,
    val outputSchema : ToolSchema? = null
){

}