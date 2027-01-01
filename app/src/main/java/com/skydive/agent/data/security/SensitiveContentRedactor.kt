package com.skydive.agent.data.security

/**
 * Masks sensitive credentials, OTP codes, payment card digits, and tokens before
 * text is sent to logs, persisted in Room history, or forwarded to an LLM provider.
 */
object SensitiveContentRedactor {

    private val GEMINI_KEY_REGEX = Regex("""AIza[0-9A-Za-z\-_]{20,}""")
    private val OPENAI_KEY_REGEX = Regex("""sk-[0-9A-Za-z\-_]{16,}""")
    private val BEARER_REGEX = Regex("""(?i)Bearer\s+[A-Za-z0-9\-._~+/]+=*""")
    private val CARD_NUMBER_REGEX = Regex("""\b(?:\d[ -]*?){13,19}\b""")
    private val OTP_LINE_REGEX = Regex(
        """(?i)(otp|one[- ]time password|verification code|security code|pin|cvv|passcode)\s*[:=\-]?\s*(\d{3,8})"""
    )
    private val HINDI_OTP_REGEX = Regex("""(?i)(ओटीपी|पिन|पासवर्ड)\s*[:=\-]?\s*(\d{3,8})""")

    fun redact(input: String): String {
        if (input.isBlank()) return input
        var out = input
        out = GEMINI_KEY_REGEX.replace(out, "[REDACTED_KEY]")
        out = OPENAI_KEY_REGEX.replace(out, "[REDACTED_KEY]")
        out = BEARER_REGEX.replace(out, "Bearer [REDACTED_TOKEN]")
        out = OTP_LINE_REGEX.replace(out) { match -> "${match.groupValues[1]}: [REDACTED_CODE]" }
        out = HINDI_OTP_REGEX.replace(out) { match -> "${match.groupValues[1]}: [REDACTED_CODE]" }
        out = CARD_NUMBER_REGEX.replace(out) { match ->
            val digitsOnly = match.value.filter(Char::isDigit)
            if (digitsOnly.length in 13..19 && passesLuhnCheck(digitsOnly)) {
                "[REDACTED_CARD_****${digitsOnly.takeLast(4)}]"
            } else {
                match.value
            }
        }
        return out
    }

    fun looksLikeSensitiveField(text: String, viewId: String, contentDesc: String): Boolean {
        val combined = "$text $viewId $contentDesc".lowercase()
        val markers = listOf(
            "password", "passcode", "pin", "otp", "cvv", "cvc",
            "card number", "card_number", "credit card", "debit card",
            "upi pin", "mpin", "secret", "api key", "api_key", "token"
        )
        return markers.any { combined.contains(it) }
    }

    fun isSensitivePackage(packageName: String): Boolean {
        val pkg = packageName.lowercase()
        val sensitiveTokens = listOf(
            "bank", "paytm", "phonepe", "paisa", "gpay", "tez", "bhim", "upi",
            "wallet", "credential", "keychain", "bitwarden", "1password", "lastpass",
            "keepass", "authy", "authenticator", "vending.billing", "paypal", "stripe",
            "cred", "razorpay", "mobikwik", "freecharge", "yono", "hdfc", "icici", "sbi", "axis"
        )
        return sensitiveTokens.any { pkg.contains(it) }
    }

    private fun passesLuhnCheck(digits: String): Boolean {
        var sum = 0
        var shouldDouble = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (shouldDouble) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            shouldDouble = !shouldDouble
        }
        return sum % 10 == 0
    }
}
