package ru.kazantsev.nsmp.common_mcp_server

import ru.kazantsev.nsmp.basic_api_connector.Connector
import ru.kazantsev.nsmp.basic_api_connector.ConnectorParams
import org.slf4j.LoggerFactory

class ManagedConnector(params: ConnectorParams) : Connector(params), AutoCloseable {
    private val log = LoggerFactory.getLogger(ManagedConnector::class.java)

    override fun close() = client.close()
}