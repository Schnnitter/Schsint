package com.example.core.engine

import com.example.core.model.TargetType
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed interface ValidationResult {
    data class Valid(
        val sanitizedTarget: String,
        val resolvedType: TargetType
    ) : ValidationResult

    data class Invalid(val reason: String) : ValidationResult
}

object InputValidator {

    private val usernameRegex = Regex("^[A-Za-z0-9._-]{2,64}$")
    private val domainRegex = Regex(
        "^(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,24}$"
    )
    private val emailRegex = Regex(
        "^[A-Za-z0-9._%+-]{1,64}@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,24}$"
    )
    private val phoneRegex = Regex("^\\+[1-9]\\d{6,14}$")

    fun validateAndResolve(rawInput: String, requestedType: TargetType): ValidationResult {
        val trimmed = rawInput.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')

        if (trimmed.isBlank()) {
            return ValidationResult.Invalid("Enter a username, domain, email, or E.164 phone number.")
        }
        if (trimmed.contains("\n") || trimmed.contains("\t")) {
            return ValidationResult.Invalid("Target must not contain line breaks or tabs.")
        }

        val resolved = when (requestedType) {
            TargetType.AUTO -> detectType(trimmed)
            else -> requestedType
        }

        if (resolved != TargetType.PHONE && trimmed.contains(" ")) {
            return ValidationResult.Invalid("Target must not contain spaces.")
        }

        return when (resolved) {
            TargetType.USERNAME -> {
                val cleanHandle = trimmed.removePrefix("@")
                if (!usernameRegex.matches(cleanHandle)) {
                    ValidationResult.Invalid(
                        "Username must be 2–64 characters using letters, digits, '.', '_' or '-'."
                    )
                } else {
                    ValidationResult.Valid(cleanHandle, TargetType.USERNAME)
                }
            }

            TargetType.DOMAIN -> {
                val cleanHost = trimmed.substringBefore('/').lowercase()
                if (!domainRegex.matches(cleanHost)) {
                    ValidationResult.Invalid(
                        "Enter a valid public domain name (e.g. example.org)."
                    )
                } else {
                    ValidationResult.Valid(cleanHost, TargetType.DOMAIN)
                }
            }

            TargetType.EMAIL -> {
                val cleanEmail = trimmed.lowercase()
                if (!emailRegex.matches(cleanEmail)) {
                    ValidationResult.Invalid(
                        "Enter a valid email address (e.g. name@example.org)."
                    )
                } else {
                    ValidationResult.Valid(cleanEmail, TargetType.EMAIL)
                }
            }

            TargetType.PHONE -> {
                val normalizedPhone = normalizePhone(trimmed)
                if (!phoneRegex.matches(normalizedPhone)) {
                    ValidationResult.Invalid(
                        "Enter an international E.164 phone number (e.g. +14155552671)."
                    )
                } else {
                    ValidationResult.Valid(normalizedPhone, TargetType.PHONE)
                }
            }

            TargetType.AUTO -> ValidationResult.Invalid("Unable to determine target type.")
        }
    }

    private fun normalizePhone(raw: String): String {
        val cleaned = raw.replace(Regex("[\\s()-]"), "")
        return if (cleaned.startsWith("+")) cleaned else "+$cleaned"
    }

    private fun detectType(input: String): TargetType {
        val phoneCandidate = normalizePhone(input)
        return when {
            input.contains("@") && !input.startsWith("@") -> TargetType.EMAIL
            (input.startsWith("+") || input.all { it.isDigit() || it in " -()" }) &&
                phoneRegex.matches(phoneCandidate) -> TargetType.PHONE
            domainRegex.matches(input.substringBefore('/').lowercase()) -> TargetType.DOMAIN
            else -> TargetType.USERNAME
        }
    }

    fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.toString())

    fun canonicalizeUrl(rawUrl: String): String {
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = (uri.scheme ?: "https").lowercase()
            val host = (uri.host ?: "").lowercase().removePrefix("www.")
            val path = (uri.path ?: "").trimEnd('/')
            val query = uri.query?.let { "?$it" } ?: ""
            "$scheme://$host$path$query"
        } catch (_: Exception) {
            rawUrl.trim().lowercase().trimEnd('/')
        }
    }
}
