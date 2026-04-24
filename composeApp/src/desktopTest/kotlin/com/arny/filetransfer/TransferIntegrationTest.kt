package com.arny.filetransfer

import com.arny.filetransfer.core.model.FileInfo
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.Result
import com.arny.filetransfer.data.network.client.TransferClient
import com.arny.filetransfer.data.network.server.TransferServer
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.platform.DesktopFileContentReader
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TransferIntegrationTest {

    @Test
    fun `desktop client transfers file to desktop server over localhost`() = runBlocking {
        val downloadsDir = Files.createTempDirectory("filetransfer-downloads").toFile()
        val sourceDir = Files.createTempDirectory("filetransfer-source").toFile()
        val sourceFile = File(sourceDir, "integration-test.txt").apply {
            writeText("FileTransfer integration payload")
        }

        val server = TransferServer { downloadsDir.absolutePath }
        val client = TransferClient(DesktopFileContentReader())
        val port = findFreePort()

        try {
            val startResult = server.start(port)
            assertTrue(startResult is Result.Success)

            val address = NetworkAddress("127.0.0.1", port)
            val pingResult = client.ping(address)
            assertTrue(pingResult is Result.Success && pingResult.data)

            val incomingFile = async {
                withTimeout(5_000) {
                    server.incomingFiles.first()
                }
            }

            val sendResults = client.sendFile(
                address = address,
                file = FileToTransfer(
                    uri = sourceFile.absolutePath,
                    name = sourceFile.name,
                    size = sourceFile.length(),
                    mimeType = "text/plain"
                )
            ).toList()

            assertTrue(sendResults.any { it is Result.Success<FileInfo> })

            val received = incomingFile.await()
            assertEquals(sourceFile.name, received.name)
            assertEquals(sourceFile.length(), received.size)

            val savedFile = File(downloadsDir, sourceFile.name)
            assertTrue(savedFile.exists())
            assertEquals(sourceFile.readText(), savedFile.readText())
        } finally {
            client.close()
            server.stop()
            downloadsDir.deleteRecursively()
            sourceDir.deleteRecursively()
        }
    }

    private fun findFreePort(): Int {
        return ServerSocket(0).use { it.localPort }
    }
}
