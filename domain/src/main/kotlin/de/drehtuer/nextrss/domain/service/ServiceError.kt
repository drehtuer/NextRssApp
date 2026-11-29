package de.drehtuer.nextrss.domain.service

/** Why a request to the Nextcloud instance failed, as far as the app needs to tell (feed-sync "Sync failure feedback"). */
sealed interface ServiceError {
    /** The server could not be reached: no network, timeout, DNS failure, or a certificate the device does not trust. */
    data object Connectivity : ServiceError

    /** The server rejected the credentials (HTTP 401). */
    data object Authentication : ServiceError

    /** The server answered with an unexpected status or a response the app cannot read. */
    data class Server(val status: Int?) : ServiceError
}

/** The outcome of a request: a value, or the [ServiceError] that prevented it. */
sealed interface ServiceResult<out T> {
    data class Success<T>(val value: T) : ServiceResult<T>

    data class Failure(val error: ServiceError) : ServiceResult<Nothing>
}
