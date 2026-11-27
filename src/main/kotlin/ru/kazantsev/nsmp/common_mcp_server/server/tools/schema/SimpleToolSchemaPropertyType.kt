package ru.kazantsev.nsmp.common_mcp_server.server.tools.schema

enum class SimpleToolSchemaPropertyType (val code : String ) {
    STRING("string"),
    BOOLEAN("boolean"),
    INTEGER("integer"),
    FLOAT("number"),
    DOUBLE("object"),
    DATE("array"),
    NULL("null"),
}