package com.facehub.app

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Turns backend, network and validation exceptions into actionable messages.
 * Unknown errors retain a short server detail instead of hiding the cause.
 */
object FacehubErrors {
    fun message(error: Throwable, fallback: String): String {
        val raw = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .trim()
        val value = raw.lowercase()

        return when {
            error is UnknownHostException || value.contains("unable to resolve host") ||
                value.contains("unknownhost") ->
                "Can't reach Facehub right now. Check your internet connection, then try again."
            error is SocketTimeoutException || value.contains("timeout") || value.contains("timed out") ->
                "The request took too long. Check your connection and try again."
            error is ConnectException || value.contains("failed to connect") ->
                "Facehub couldn't connect to the server. Please try again in a moment."
            error is SSLException || value.contains("sslhandshake") || value.contains("certpath") ->
                "A secure connection to Facehub couldn't be established. Check your device date and internet connection."
            value.contains("invalid login credentials") || value.contains("invalid_credentials") ->
                "Email or password is incorrect. Check your details or use Forgot password."
            value.contains("email not confirmed") || value.contains("email_not_confirmed") ->
                "Your email isn't verified yet. Enter the 6-digit code sent to your inbox."
            value.contains("user already registered") || value.contains("already been registered") ||
                value.contains("email address is already") ->
                "An account already exists with this email. Sign in or use Forgot password."
            value.contains("otp") && (value.contains("expired") || value.contains("invalid")) ||
                value.contains("token has expired") || value.contains("invalid token") ->
                "That 6-digit code is invalid or expired. Request a new code and try again."
            value.contains("rate limit") || value.contains("too many requests") ||
                value.contains("email rate limit") ->
                "Too many attempts. Wait a little before requesting another email or code."
            value.contains("smtp") || value.contains("error sending") || value.contains("email provider") ->
                "Facehub couldn't send the email. The email delivery service needs checking; try again later."
            value.contains("row-level security") || value.contains("row level security") ||
                value.contains("violates row-level") || value.contains("permission denied") ||
                value.contains("not authorized") || value.contains("unauthorized") ->
                "Facehub blocked this action because your account doesn't have permission. Check your sign-in and database access rules."
            value.contains("relation") && (value.contains("does not exist") || value.contains("not found")) ||
                value.contains("could not find the table") || value.contains("schema cache") ->
                "This Facehub feature isn't set up in the database yet. The required table or database schema is missing."
            value.contains("duplicate key") || value.contains("unique constraint") ->
                "That value is already in use. Choose a different username or try a different entry."
            value.contains("foreign key") ->
                "That item is no longer available or the selected account doesn't exist. Refresh and try again."
            value.contains("invalid input syntax") && value.contains("uuid") ->
                "That user or conversation ID is invalid. Check the ID and try again."
            value.contains("jwt") || value.contains("session") && value.contains("expired") ||
                value.contains("refresh token") ->
                "Your session has expired. Sign in again to continue."
            value.contains("no address associated") || value.contains("network is unreachable") ->
                "Your device is offline. Reconnect to the internet and try again."
            value.contains("400") || value.contains("bad request") ->
                "The server rejected the request. Check the information you entered and try again."
            value.contains("401") ->
                "Your sign-in has expired. Sign in again and retry."
            value.contains("403") ->
                "You don't have permission to do that."
            value.contains("404") ->
                "The requested Facehub resource wasn't found. Refresh and try again."
            value.contains("500") || value.contains("502") || value.contains("503") ||
                value.contains("504") || value.contains("server error") ->
                "Facehub's server is temporarily unavailable. Please try again shortly."
            raw.isNotBlank() && raw.length <= 180 -> raw
            else -> fallback
        }
    }
}
