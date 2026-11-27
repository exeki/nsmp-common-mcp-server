package ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.impl

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import ru.kazantsev.nsmp.common_mcp_server.server.tools.schema.abst.AToolSchemaProperty

class AnyToolSchemaProperty (
    name : String,
    val list :List<AToolSchemaProperty>,
    description: String,
): AToolSchemaProperty (
    name,
    "anyOf",
    description
) {
    override fun toJson(): JsonObject {
        return buildJsonObject {
            put("anyOf", buildJsonArray {
                list.forEach {
                    add(it.toJson())
                }
            })
        }
    }
}