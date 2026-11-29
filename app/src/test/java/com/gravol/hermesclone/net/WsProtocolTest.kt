package com.gravol.hermesclone.net

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.net.ProtocolException

class WsProtocolTest {
    @Test fun ackBetweenPollAndSendSurvivesNextSend() = kotlinx.coroutines.runBlocking {
        val server = okhttp3.mockwebserver.MockWebServer()
        val http = okhttp3.OkHttpClient()
        server.enqueue(okhttp3.mockwebserver.MockResponse().withWebSocketUpgrade(object : okhttp3.WebSocketListener() {
            override fun onMessage(webSocket: okhttp3.WebSocket, text: String) {
                val id = Json.parseToJsonElement(text).jsonObject.getValue("id")
                if (id.toString() != "\"heartbeat-1\"") webSocket.send("{\"id\":$id,\"result\":null}")
            }
        }))
        val client = WsClient(http, server.url("/").toString().replaceFirst("http", "ws"), WsClient.SUBPROTOCOL_BASE)
        try {
            client.connect(); client.awaitOpen()
            assertFalse(client.takeHeartbeatAck()); assertTrue(client.sendHeartbeat())
            // Server frames are ordered: the RPC reply proves ACK 0 has been processed.
            client.rpc("barrier", buildJsonObject {})
            assertTrue(client.sendHeartbeat()); assertTrue(client.takeHeartbeatAck()); assertFalse(client.takeHeartbeatAck())
        } finally { client.cancel(); server.shutdown(); http.dispatcher.executorService.shutdown() }
    }
    private fun decode(text: String) = decodeRpcReply(Json.parseToJsonElement(text).jsonObject)
    @Test fun legitimateNullOrObject() {
        assertSame(JsonNull, decode("""{"result":null}""")); assertEquals(buildJsonObject {}, decode("""{"result":{}}"""))
    }
    @Test fun refusedIsNotMalformed() {
        val e = assertThrows(WsClient.RpcException::class.java) { decode("""{"error":{"code":4018,"message":"refused"}}""") }; assertEquals(4018,e.code)
    }
    @Test fun malformedIsNeverSuccessOrKnownRefusal() {
        for (frame in listOf("{}", """{"error":{},"result":null}""", """{"error":null}""", """{"error":{"code":"4018","message":"bad"}}""", """{"error":{"code":4018,"message":42}}""")) {
            assertThrows(ProtocolException::class.java) { decode(frame) }
        }
    }
}
