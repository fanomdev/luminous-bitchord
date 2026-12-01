package com.luminous.app.data.remote

import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Turns low-level failures into honest, actionable UI messages. */
fun explain(throwable: Throwable, baseUrl: String): String = when (throwable) {
    is UnknownHostException, is ConnectException ->
        "Cannot reach the backend at $baseUrl. On an emulator use http://10.0.2.2:8000; " +
            "on a physical device use your computer's LAN address (e.g. http://192.168.1.10:8000)."
    is SocketTimeoutException ->
        "The backend at $baseUrl took too long to respond. Check that it is running."
    is HttpException -> when (throwable.code()) {
        404 -> "Backend endpoint not found (HTTP 404). Check the API version."
        500, 502, 503 -> "Backend error (HTTP ${throwable.code()}). Check backend logs."
        else -> "Backend returned HTTP ${throwable.code()}."
    }
    is IOException -> "Network error talking to $baseUrl: ${throwable.message ?: "unknown"}"
    else -> "Unexpected error (${throwable.javaClass.simpleName}): ${throwable.message ?: "unknown"}"
}
