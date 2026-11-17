package ru.kazantsev.nsmp.common_mcp_server

import ru.kazantsev.nsmp.basic_api_connector.Connector
import ru.kazantsev.nsmp.basic_api_connector.ConnectorParams

class ManagedConnector(params: ConnectorParams) : Connector(params), AutoCloseable {
    override fun close() = client.close()
}