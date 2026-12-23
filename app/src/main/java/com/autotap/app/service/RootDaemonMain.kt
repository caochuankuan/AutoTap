package com.autotap.app.service

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Looper
import android.os.SystemClock
import com.autotap.app.backend.PrivilegedUiEngine
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Entry point launched via `su -c "CLASSPATH=<apk> app_process / com.autotap.app.service.RootDaemonMain <socket>"`.
 * Keeps a single uid=0 UiAutomation instance alive and serves newline-delimited JSON commands.
 */
object RootDaemonMain {
    private const val MAX_IDLE_MS = 120_000L
    private const val WATCHDOG_INTERVAL_MS = 5_000L

    @Volatile
    private var lastClientAt: Long = 0L

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.isEmpty()) return
        val socketName = args[0]

        if (Looper.getMainLooper() == null) {
            Looper.prepareMainLooper()
        }

        lastClientAt = SystemClock.elapsedRealtime()
        val engine = PrivilegedUiEngine()

        Runtime.getRuntime().addShutdownHook(Thread {
            engine.destroy()
        })

        // Auto-exit when idle so a killed app cannot leave a wedged root UiAutomation behind.
        thread(isDaemon = true, name = "rootui-watchdog") {
            while (true) {
                Thread.sleep(WATCHDOG_INTERVAL_MS)
                if (SystemClock.elapsedRealtime() - lastClientAt > MAX_IDLE_MS) {
                    engine.destroy()
                    exitProcess(0)
                }
            }
        }

        val server = LocalServerSocket(socketName)
        try {
            while (true) {
                val client = server.accept()
                handleClient(client, engine)
            }
        } finally {
            runCatching { server.close() }
            engine.destroy()
        }
    }

    private fun handleClient(socket: LocalSocket, engine: PrivilegedUiEngine) {
        socket.use { sock ->
            val reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
            while (true) {
                val line = reader.readLine() ?: break
                lastClientAt = SystemClock.elapsedRealtime()
                val response = processCommand(line, engine)
                writer.write(response)
                writer.newLine()
                writer.flush()
                if (line.contains("\"op\":\"destroy\"")) {
                    engine.destroy()
                    thread(isDaemon = true) {
                        Thread.sleep(50)
                        exitProcess(0)
                    }
                    return
                }
            }
        }
    }

    private fun processCommand(line: String, engine: PrivilegedUiEngine): String {
        return try {
            val req = JSONObject(line)
            val op = req.optString("op")
            val resp = JSONObject().put("ok", true)
            when (op) {
                "ping" -> resp.put("data", engine.ping())
                "dump" -> resp.put("data", engine.dumpNodesJson())
                "tap" -> resp.put("data", engine.tap(req.optInt("x"), req.optInt("y")))
                "swipe" -> resp.put(
                    "data",
                    engine.swipe(
                        req.optInt("sx"),
                        req.optInt("sy"),
                        req.optInt("ex"),
                        req.optInt("ey"),
                        req.optInt("dur", 380),
                    ),
                )
                "back" -> resp.put("data", engine.pressBack())
                "input" -> resp.put(
                    "data",
                    engine.inputText(req.optString("text"), req.optBoolean("clear", false)),
                )
                "launch" -> resp.put(
                    "data",
                    engine.launchComponent(req.optString("pkg"), req.optString("act")),
                )
                "release" -> {
                    engine.disconnectUiAutomation()
                    resp.put("data", "released")
                }
                "destroy" -> resp.put("data", "bye")
                else -> resp.put("ok", false).put("err", "unknown op: $op")
            }
            resp.toString()
        } catch (t: Throwable) {
            JSONObject()
                .put("ok", false)
                .put("err", t.message ?: t.javaClass.simpleName)
                .toString()
        }
    }
}
