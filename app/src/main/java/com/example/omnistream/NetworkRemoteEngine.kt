package com.example.omnistream

import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

enum class RemoteCommandType {
    UP, DOWN, LEFT, RIGHT, SELECT, BACK,
    PLAY_PAUSE, SEEK_BACK, SEEK_FORWARD,
    VOLUME_UP, VOLUME_DOWN, TEXT
}

data class RemoteCommand(
    val type: RemoteCommandType,
    val payload: String = ""
)

data class DiscoveredTvDevice(
    val name: String,
    val ip: String
)

class TvRemoteServer(
    private val httpPort: Int = 8765,
    private val discoveryPort: Int = 8766,
    private val scope: CoroutineScope
) {
    private val _commands = MutableSharedFlow<RemoteCommand>(extraBufferCapacity = 32)
    val commands = _commands.asSharedFlow()

    private var httpJob: Job? = null
    private var udpJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null

    fun start() {
        startHttpServer()
        startUdpDiscoveryResponder()
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        runCatching { udpSocket?.close() }
        serverSocket = null
        udpSocket = null
        httpJob?.cancel()
        udpJob?.cancel()
    }

    private fun startHttpServer() {
        if (httpJob?.isActive == true) return
        httpJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val socket = ServerSocket(httpPort)
                serverSocket = socket
                while (isActive && !socket.isClosed) {
                    val client = socket.accept()
                    launch { handleHttpClient(client) }
                }
            }
        }
    }

    private fun startUdpDiscoveryResponder() {
        if (udpJob?.isActive == true) return
        udpJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ds = DatagramSocket(discoveryPort).apply { broadcast = true }
                udpSocket = ds
                val buf = ByteArray(256)
                while (isActive && !ds.isClosed) {
                    val packet = DatagramPacket(buf, buf.size)
                    ds.receive(packet)
                    val msg = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                    if (msg == "OMNISTREAM_DISCOVER") {
                        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                        val reply = "OMNISTREAM_HERE|$deviceName".toByteArray(Charsets.UTF_8)
                        val responsePacket = DatagramPacket(
                            reply,
                            reply.size,
                            packet.address,
                            packet.port
                        )
                        ds.send(responsePacket)
                    }
                }
            }
        }
    }

    private suspend fun handleHttpClient(client: Socket) {
        client.use { sock ->
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val writer = OutputStreamWriter(sock.getOutputStream())
            val reqLine = reader.readLine() ?: return
            val path = reqLine.split(" ").getOrNull(1).orEmpty()
            val query = path.substringAfter("?", "")
            val params = query.split("&").mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                        URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                } else null
            }.toMap()

            val op = params["op"]?.uppercase().orEmpty()
            val payload = params["val"].orEmpty()
            val cmdType = runCatching { RemoteCommandType.valueOf(op) }.getOrNull()

            if (cmdType != null) {
                _commands.emit(RemoteCommand(cmdType, payload))
                writer.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\n\r\nOK")
            } else {
                writer.write("HTTP/1.1 400 Bad Request\r\nContent-Type: text/plain\r\nContent-Length: 3\r\n\r\nERR")
            }
            writer.flush()
        }
    }

    companion object {
        fun getLocalIpAddress(): String {
            return runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList()
                    ?.flatMap { it.inetAddresses.toList() }
                    ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                    ?.hostAddress
            }.getOrNull() ?: "Wi-Fi Yok"
        }
    }
}

object PhoneRemoteClient {
    suspend fun discoverDevices(discoveryPort: Int = 8766): List<DiscoveredTvDevice> =
        withContext(Dispatchers.IO) {
            val found = mutableMapOf<String, DiscoveredTvDevice>()
            runCatching {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = 1200
                    val sendData = "OMNISTREAM_DISCOVER".toByteArray(Charsets.UTF_8)
                    val packet = DatagramPacket(
                        sendData,
                        sendData.size,
                        InetAddress.getByName("255.255.255.255"),
                        discoveryPort
                    )
                    socket.send(packet)

                    val recvBuf = ByteArray(256)
                    val deadline = System.currentTimeMillis() + 1300L
                    while (System.currentTimeMillis() < deadline) {
                        val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
                        socket.receive(recvPacket)
                        val text = String(recvPacket.data, 0, recvPacket.length, Charsets.UTF_8).trim()
                        if (text.startsWith("OMNISTREAM_HERE|")) {
                            val ip = recvPacket.address.hostAddress ?: continue
                            val name = text.substringAfter("|", "OmniStream Ekran")
                            found[ip] = DiscoveredTvDevice(name = name, ip = ip)
                        }
                    }
                }
            }
            found.values.toList()
        }

    suspend fun sendCommand(
        tvIp: String,
        type: RemoteCommandType,
        payload: String = "",
        httpPort: Int = 8765
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanIp = tvIp.trim()
            require(cleanIp.isNotEmpty()) { "Lütfen TV IP adresi seçin veya girin." }
            val op = URLEncoder.encode(type.name, "UTF-8")
            val valEnc = URLEncoder.encode(payload, "UTF-8")
            val url = if (payload.isNotEmpty()) {
                "http://$cleanIp:$httpPort/cmd?op=$op&val=$valEnc"
            } else {
                "http://$cleanIp:$httpPort/cmd?op=$op"
            }
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2500
                readTimeout = 2500
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code !in 200..299) error("HTTP $code")
        }
    }
}
