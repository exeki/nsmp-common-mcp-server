package ru.kazantsev.nsmp.common_mcp_server

import com.fasterxml.jackson.databind.JsonNode
import org.apache.hc.core5.http.ClassicHttpResponse
import org.apache.hc.core5.http.ContentType
import org.apache.hc.core5.http.HttpEntity
import org.apache.hc.core5.http.io.entity.EntityUtils
import org.apache.hc.core5.http.io.entity.StringEntity
import ru.kazantsev.nsmp.basic_api_connector.Connector
import org.slf4j.LoggerFactory
import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.util.Base64
import java.util.Date
import java.util.function.Function

class ConnectorTools(internal val connectorProvider: () -> Connector) {
    private val log = LoggerFactory.getLogger(ConnectorTools::class.java)


    data class Tool(val name: String, val method: Method,
                    val parameters: List<String>, val description: String)

    val tools: List<Tool> = json.readTree(requireNotNull(javaClass.getResourceAsStream("/connector-methods.json")))
        .map { entry ->
            val methodName = entry["method"].asText()
            val types = entry["types"].map { it.asText() }
            val method = Connector::class.java.declaredMethods.single { m ->
                m.name == methodName && m.parameterTypes.map { it.simpleName } == types
            }
            val names = entry["parameters"].map { it.asText() }
            val overloaded = Connector::class.java.declaredMethods.count { it.name == methodName } > 1
            val name = if (overloaded) methodName + "__" + types.joinToString("_").replace("[]", "Array")
                .ifEmpty { "noArgs" } else methodName
            Tool(name, method, names, entry["description"].asText())
        }

    fun list(): List<Map<String, Any>> = tools.map { tool ->
        mapOf("name" to tool.name, "description" to tool.description,
            "inputSchema" to mapOf("type" to "object", "additionalProperties" to false,
                "properties" to tool.parameters.mapIndexed { i, name ->
                    name to schema(tool.method.genericParameterTypes[i])
                }.toMap(), "required" to tool.parameters))
    }

    private fun schema(type: Type): Map<String, Any> {
        if (type is ParameterizedType) {
            val raw = type.rawType as Class<*>
            if (List::class.java.isAssignableFrom(raw)) return mapOf("type" to "array", "items" to schema(type.actualTypeArguments[0]))
            if (Map::class.java.isAssignableFrom(raw)) return mapOf("type" to "object", "additionalProperties" to schema(type.actualTypeArguments[1]))
            if (Function::class.java.isAssignableFrom(raw)) return mapOf("type" to "string", "enum" to listOf("text", "json", "base64"))
        }
        return when (type) {
            String::class.java -> mapOf("type" to "string")
            Long::class.javaObjectType, Int::class.javaObjectType -> mapOf("type" to listOf("integer", "null"))
            ByteArray::class.java -> mapOf("type" to "string", "description" to "Base64-encoded bytes")
            File::class.java -> mapOf("type" to "string", "description" to "Path to a file on the MCP server")
            Date::class.java -> mapOf("type" to "string", "description" to "Date: yyyy-MM-dd HH:mm:ss (server timezone)")
            HttpEntity::class.java -> mapOf("type" to "object", "properties" to mapOf("body" to mapOf("type" to "string"), "contentType" to mapOf("type" to "string")), "required" to listOf("body", "contentType"), "additionalProperties" to false)
            else -> emptyMap()
        }
    }

    private fun validate(value: JsonNode, schema: Map<String, Any>) {
        val types = schema["type"]?.let { if (it is List<*>) it else listOf(it) } ?: return
        require(types.any { when (it) {
            "null" -> value.isNull
            "string" -> value.isTextual
            "integer" -> value.isIntegralNumber && value.canConvertToLong()
            "object" -> value.isObject
            "array" -> value.isArray
            else -> false
        } }) { "Invalid argument type" }
        if (value.isNull) return
        (schema["enum"] as? List<*>)?.let { require(value.asText() in it) { "Invalid response format" } }
        @Suppress("UNCHECKED_CAST")
        if (value.isArray) value.forEach { validate(it, schema["items"] as Map<String, Any>) }
        @Suppress("UNCHECKED_CAST")
        if (value.isObject) {
            val props = schema["properties"] as? Map<String, Map<String, Any>>
            if (props != null) {
                require(value.fieldNames().asSequence().all { it in props }) { "Unknown argument property" }
                (schema["required"] as? List<*>)?.forEach { require(value.has(it as String)) { "Missing property: $it" } }
                props.forEach { (name, s) -> value[name]?.let { validate(it, s) } }
            } else (schema["additionalProperties"] as? Map<String, Any>)?.let { s -> value.forEach { validate(it, s) } }
        }
    }

    private fun convert(value: JsonNode, type: Type): Any? {
        if (value.isNull) return null
        if (type == HttpEntity::class.java) return StringEntity(value["body"].asText(), ContentType.parse(value["contentType"].asText()))
        if (type is ParameterizedType && type.rawType == Function::class.java) {
            val mode = value.asText()
            return Function<ClassicHttpResponse, Any?> { response ->
                when (mode) {
                    "base64" -> Base64.getEncoder().encodeToString(EntityUtils.toByteArray(response.entity))
                    "json" -> json.readTree(EntityUtils.toString(response.entity, Charsets.UTF_8))
                    else -> EntityUtils.toString(response.entity, Charsets.UTF_8)
                }
            }
        }
        return json.convertValue(value, json.typeFactory.constructType(type))
    }

    fun call(name: String, arguments: JsonNode): Map<String, Any> {
        val tool = tools.singleOrNull { it.name == name } ?: throw IllegalArgumentException("Unknown tool: $name")
        require(arguments.isObject) { "Arguments must be an object" }
        require(arguments.fieldNames().asSequence().all { it in tool.parameters }) { "Unknown argument" }
        val args = tool.parameters.mapIndexed { i, p ->
            require(arguments.has(p)) { "Missing argument: $p" }
            validate(arguments[p], schema(tool.method.genericParameterTypes[i]))
            convert(arguments[p], tool.method.genericParameterTypes[i])
        }.toTypedArray()
        return try {
            val result = tool.method.invoke(connectorProvider(), *args)
            mapOf("content" to listOf(mapOf("type" to "text", "text" to json.writeValueAsString(result))), "isError" to false)
        } catch (e: Exception) {
            // Connector exceptions can contain URLs with accessKey and request bodies.
            mapOf("content" to listOf(mapOf("type" to "text", "text" to "Connector operation failed (${(e.cause ?: e).javaClass.simpleName})")), "isError" to true)
        }
    }
}
