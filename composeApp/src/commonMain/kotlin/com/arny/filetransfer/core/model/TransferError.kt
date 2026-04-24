package com.arny.filetransfer.core.model

sealed class TransferError {
    abstract val message: String
    open val cause: Throwable? = null

    data class ConnectionFailed(val host: String, val port: Int) : TransferError() {
        override val message: String = "Не удалось подключиться к $host:$port"
    }
    data class HostUnreachable(val host: String) : TransferError() {
        override val message: String = "Хост недоступен: $host"
    }
    data class ConnectionLost(val reason: String? = null) : TransferError() {
        override val message: String = "Соединение потеряно: ${reason ?: "неизвестная причина"}"
    }
    data class FileNotFound(val path: String) : TransferError() {
        override val message: String = "Файл не найден: $path"
    }
    data class InsufficientStorage(val required: Long, val available: Long) : TransferError() {
        override val message: String = "Недостаточно места. Требуется: ${FileInfo.formatFileSize(required)}, доступно: ${FileInfo.formatFileSize(available)}"
    }
    data class FileNameConflict(val name: String) : TransferError() {
        override val message: String = "Файл с именем '$name' уже существует"
    }
    data class TransferCancelled(val fileName: String) : TransferError() {
        override val message: String = "Передача отменена: $fileName"
    }
    data class ChecksumMismatch(val expected: String, val actual: String) : TransferError() {
        override val message: String = "Ошибка целостности: ожидалось $expected, получено $actual"
    }
    data class ProtocolError(val details: String) : TransferError() {
        override val message: String = "Ошибка протокола: $details"
    }
    data class Timeout(val operation: String) : TransferError() {
        override val message: String = "Таймаут операции: $operation"
    }
    data class ServerError(val code: Int, val serverMessage: String?) : TransferError() {
        override val message: String = "Ошибка сервера: $code ${serverMessage ?: ""}"
    }
    data class Unknown(val details: String, override val cause: Throwable? = null) : TransferError() {
        override val message: String = "Неизвестная ошибка: $details"
    }
}
