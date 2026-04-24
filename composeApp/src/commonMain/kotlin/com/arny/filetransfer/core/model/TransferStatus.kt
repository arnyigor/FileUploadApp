package com.arny.filetransfer.core.model

enum class TransferStatus {
    IDLE,           // Ожидание
    CONNECTING,     // Подключение
    SENDING,        // Отправка
    RECEIVING,      // Приём
    COMPLETED,      // Завершено
    FAILED,         // Ошибка
    CANCELLED;      // Отменено
    
    val isActive: Boolean get() = this in listOf(CONNECTING, SENDING, RECEIVING)
    val isFinished: Boolean get() = this in listOf(COMPLETED, FAILED, CANCELLED)
}
