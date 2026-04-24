package com.arny.filetransfer.platform

import com.arny.filetransfer.core.model.FileAvailability
import com.arny.filetransfer.core.model.TransferHistoryItem

interface HistoryFileChecker {
    fun check(item: TransferHistoryItem): FileAvailability
}
