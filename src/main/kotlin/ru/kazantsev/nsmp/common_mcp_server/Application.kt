package ru.kazantsev.nsmp.common_mcp_server

import io.ktor.server.cio.EngineMain
import io.ktor.server.config.ApplicationConfig
import org.slf4j.LoggerFactory
import ru.kazantsev.nsmp.basic_api_connector.Connector
import ru.kazantsev.nsmp.basic_api_connector.ConnectorParams
import kotlin.system.exitProcess



class Application {
    companion object {
        private val log = LoggerFactory.getLogger(Application::class.java)

        fun parseConnectorParams(config: ApplicationConfig): ConnectorParams {
            val id = config.property("nsmp.installationId").getString()
            val host = config.propertyOrNull("nsmp.host")?.getString()
            return if (host != null) {
                ConnectorParams(
                    id, config.property("nsmp.scheme").getString(), host,
                    config.property("nsmp.accessKey").getString(),
                    config.property("nsmp.ignoreSsl").getString().toBooleanStrict(),
                )
            } else {
                config.propertyOrNull("nsmp.configPath")?.getString()?.let {
                    ConnectorParams.byConfigFileInPath(id, it)
                } ?: ConnectorParams.byConfigFile(id)
            }
        }

        @JvmStatic
        fun main(args: Array<String>) {
            try {
                EngineMain.main(args)
            } catch (e: Exception) {
                // Configuration/connector exceptions may contain credentials.
                log.error("MCP server stopped: {}. Check application configuration.", e.javaClass.simpleName)
                exitProcess(1)
            }
        }
    }
}

