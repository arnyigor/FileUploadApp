package com.arny.filetransfer.platform

import java.io.File

class DesktopFileContentReader : FileContentReader {
    override fun readBytes(uri: String): ByteArray {
        return File(uri).readBytes()
    }
}
