package ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.impl

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.abst.AToolSchemaProperty

class ObjectToolSchemaProperty(
    name: String,
    val properties: List<AToolSchemaProperty>,
    description: String?
) : AToolSchemaProperty(name, "object", description) {
    override fun toJson(): JsonObject {
        return buildJsonObject {
            put("type", type)
            put("description", description)
            put("properties", buildJsonObject {
                properties.forEach { property ->
                    put(property.name, property.toJson())
                }
            })
        }
    }
}