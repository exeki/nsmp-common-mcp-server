package ru.kazantsev.nsmp.common_mcp_server.server.tools.executors.abst

import org.slf4j.LoggerFactory
import ru.kazantsev.nsmp.basic_api_connector.Connector

abstract class AConnectorToolExecutor(
    protected val connector: () -> Connector
) : IToolExecutor {
    protected  val log = LoggerFactory.getLogger(this::class.java)
}

