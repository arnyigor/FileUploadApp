package com.arny.filetransfer.core.util

import kotlinx.datetime.Clock
import kotlin.random.Random

fun createTransferId(): String {
    val timestamp = Clock.System.now().toEpochMilliseconds()
    val randomPart = Random.nextLong().toString(radix = 36)
    return "$timestamp-$randomPart"
}
