package ru.kazantsev.nsmp.common_mcp_server

import io.ktor.server.config.ApplicationConfig

data class HttpSettings(
    val token: String,
    val sessionIdleMinutes: Int = 30,
    val maxSessions: Int = 1000,
) {
    init {
        require(token.length >= 32 && token.none { it.isWhitespace() }) { "MCP_AUTH_TOKEN must contain at least 32 non-whitespace characters" }
        require(sessionIdleMinutes > 0 && maxSessions > 0)
    }
    companion object {
        fun from(config: ApplicationConfig) = HttpSettings(
            token = config.property("mcp.authToken").getString(),
            sessionIdleMinutes = config.property("mcp.sessionIdleMinutes").getString().toInt(),
            maxSessions = config.property("mcp.maxSessions").getString().toInt(),
        )
    }
}