package ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.abst

import kotlinx.serialization.json.JsonObject

interface IToolSchemaProperty {

    fun toJson(): JsonObject
}