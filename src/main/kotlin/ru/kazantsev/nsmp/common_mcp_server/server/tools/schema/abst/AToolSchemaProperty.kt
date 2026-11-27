package ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.abst


abstract class AToolSchemaProperty (
    val name: String,
    val type: String,
    val description: String?
) : IToolSchemaProperty