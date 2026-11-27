package ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.impl

import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import org.slf4j.LoggerFactory
import ru.kazantsev.nsmp.basic_api_connector.Connector

class VersionToolExecutor(private val connector: () -> Connector) :
    TypedToolExecutor<VersionToolExecutor.Arguments>(Arguments.serializer()) {
    private val log = LoggerFactory.getLogger(VersionToolExecutor::class.java)

    override val name = "version"
    override val description = "Получить версию приложения инсталляции"
    override val inputSchema = ToolSchema(properties = JsonObject(emptyMap()), required = emptyList())

    @Serializable
    class Arguments

    override suspend fun executeTyped(arguments: Arguments): String = connector().version()
}
