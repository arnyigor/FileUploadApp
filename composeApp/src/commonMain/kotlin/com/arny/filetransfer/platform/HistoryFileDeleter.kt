package com.arny.filetransfer.platform

import com.arny.filetransfer.core.model.TransferHistoryItem

interface HistoryFileDeleter {
    fun delete(item: TransferHistoryItem): Boolean
}
