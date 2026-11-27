package ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.impl

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.SimpleToolSchemaPropertyType
import ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.abst.AToolSchemaProperty

class EnumToolSchemaProperty(
    name: String,
    val values: List<String>,
    description: String,
) : AToolSchemaProperty(name, "string", description) {
    override fun toJson(): JsonObject {
        return buildJsonObject {
            put(name, buildJsonObject {
                put("type", SimpleToolSchemaPropertyType.STRING.name)
                put("enum", buildJsonArray {
                    for (value in values) {
                        add(JsonPrimitive(value))
                    }
                })
                put("description", description)
            })
        }
    }
}