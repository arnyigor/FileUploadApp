package com.arny.filetransfer.domain.usecase

import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.Result
import com.arny.filetransfer.domain.repository.TransferRepository

class CheckConnectionUseCase(
    private val transferRepository: TransferRepository
) {
    suspend operator fun invoke(address: NetworkAddress): Result<Boolean> {
        return transferRepository.ping(address)
    }
}

class DisconnectFromServerUseCase(
    private val transferRepository: TransferRepository
) {
    suspend operator fun invoke(address: NetworkAddress): Result<Unit> {
        return transferRepository.disconnect(address)
    }
}

class SendFileUseCase(
    private val transferRepository: TransferRepository
) {
    suspend operator fun invoke(
        address: NetworkAddress,
        file: com.arny.filetransfer.domain.model.FileToTransfer
    ) = transferRepository.sendFile(address, file)
}

class StartServerUseCase(
    private val serverRepository: com.arny.filetransfer.domain.repository.ServerRepository
) {
    suspend operator fun invoke(port: Int) = serverRepository.start(port)
}

class StopServerUseCase(
    private val serverRepository: com.arny.filetransfer.domain.repository.ServerRepository
) {
    suspend operator fun invoke() = serverRepository.stop()
}
