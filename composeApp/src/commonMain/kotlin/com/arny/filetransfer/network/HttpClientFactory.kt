package com.arny.filetransfer.network

import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json

expect object HttpClientFactory {
    fun create(): HttpClient
}

internal fun appJson(): Json {
    return Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = false
    }
}
