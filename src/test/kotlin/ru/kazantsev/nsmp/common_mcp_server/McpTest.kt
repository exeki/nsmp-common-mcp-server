package ru.kazantsev.nsmp.common_mcp_server

import com.sun.net.httpserver.HttpServer
import org.apache.hc.core5.net.URIBuilder
import ru.kazantsev.nsmp.common_mcp_server.ConnectorTools
import ru.kazantsev.nsmp.basic_api_connector.Connector
import ru.kazantsev.nsmp.basic_api_connector.ConnectorParams
import java.net.InetSocketAddress
import java.lang.reflect.Modifier
import java.nio.file.Files
import kotlin.test.*
import kotlin.text.get

class McpTest {
    private fun tools() = ConnectorTools { error("Connection must not be used") }
    @Test fun `catalog covers every public operation and overload`() {
        val tools = tools()
        val expected = Connector::class.java.declaredMethods.filter { Modifier.isPublic(it.modifiers) && it.name != "setObjectMapper" }.toSet()
        assertEquals(expected, tools.tools.map { it.method }.toSet())
        assertEquals(43, tools.tools.size)
        assertEquals(43, tools.list().map { it["name"] }.toSet().size)
    }

    @Test fun `connector arguments and results travel through local HTTP`() {
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var body = ""
        var path = ""
        var fail = false
        http.createContext("/") { exchange ->
            path = exchange.requestURI.path
            body = exchange.requestBody.readAllBytes().toString(Charsets.UTF_8)
            val response = """{"ok":true}""".toByteArray()
            exchange.sendResponseHeaders(if (fail) 500 else 200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        http.start()
        try {
            val connector = object : Connector(ConnectorParams("test", "http", "127.0.0.1", "secret-value", false)) {
                override fun getBasicUriBuilder(): URIBuilder = super.getBasicUriBuilder().setPort(http.address.port)
            }
            val tools = ConnectorTools { connector }
            fun call(method: String, args: String, types: List<String>? = null): Map<String, Any> {
                val tool = tools.tools.single { it.method.name == method && (types == null || it.method.parameterTypes.map { p -> p.simpleName } == types) }
                return tools.call(tool.name, json.readTree(args))
            }
            assertEquals(false, call("create", """{"metaClassCode":"serviceCall","attributes":{"title":"Привет","count":2}}""")["isError"])
            assertEquals("/sd/services/rest/create/serviceCall", path)
            assertEquals("Привет", json.readTree(body)["title"].asText())
            assertEquals(false, call("addFile", """{"targetObjectUuid":"test","fileBytes":"SGVsbG8=","fileName":"test.txt"}""", listOf("String", "byte[]", "String"))["isError"])
            assertTrue(body.contains("Hello"))
            val file = Files.createTempFile("mcp-test", ".txt")
            try {
                Files.writeString(file, "file content")
                call("addFile", json.writeValueAsString(mapOf("targetObjectUuid" to "test", "files" to listOf(file.toString()))), listOf("String", "List"))
                assertTrue(body.contains("file content"))
            } finally { Files.delete(file) }
            val result = call("execPost", """{"httpEntity":{"body":"payload","contentType":"text/plain"},"methodName":"modules.test.run","params":"{}","responseMapper":"json"}""", listOf("HttpEntity", "String", "String", "Function"))
            assertEquals("payload", body)
            assertTrue(result.toString().contains("ok"))
            assertFailsWith<IllegalArgumentException> { call("create", """{"metaClassCode":"x","attributes":{},"unknown":1}""") }
            fail = true
            val failure = call("version", "{}")
            assertEquals(true, failure["isError"])
            assertFalse(failure.toString().contains("secret-value"))
        } finally { http.stop(0) }
    }
}

