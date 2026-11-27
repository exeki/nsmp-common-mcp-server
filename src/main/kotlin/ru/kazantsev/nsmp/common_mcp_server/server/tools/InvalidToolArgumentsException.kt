package ru.kazantsev.nsmp.common_mcp_server.server.tools

/** Marks invalid input separately from a failure inside the connector. */
class InvalidToolArgumentsException : IllegalArgumentException()
