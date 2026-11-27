package ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.impl

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.SimpleToolSchemaPropertyType
import ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.abst.AToolSchemaProperty

class SimpleToolSchemaProperty(
    name: String,
    type: SimpleToolSchemaPropertyType,
    description: String,
) : AToolSchemaProperty(name, type.code, description) {
    override fun toJson(): JsonObject {
        return buildJsonObject {
            put("type", type)
            put("description", description)
        }
    }
}