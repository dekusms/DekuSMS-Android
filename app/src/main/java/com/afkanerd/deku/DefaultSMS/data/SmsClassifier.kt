package com.afkanerd.deku.DefaultSMS.data

enum class SmsMessageCategory {
    ALL,
    OTP,
    REGULAR,
    SPAM,
}

data class SmsClassification(
    val category: SmsMessageCategory,
    val otpCode: String? = null,
)

object SmsClassifier {
    private val otpContext = Regex(
        "\\b(?:otp|one[ -]?time(?:\\s+(?:password|passcode|code))?|verification|verify|passcode|password|authentication|login|security|confirm(?:ation)?)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val candidateCode = Regex(
        "(?<![A-Z0-9])[A-Z0-9]{4,8}(?![A-Z0-9])",
        RegexOption.IGNORE_CASE,
    )
    private val spamSignals = Regex(
        "\\b(?:lottery|prize|winner|free gift|cash reward|claim now|loan offer|instant loan|earn money|work from home|investment opportunity|click here)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun classify(body: String): SmsClassification {
        extractOtpCode(body)?.let { code ->
            return SmsClassification(SmsMessageCategory.OTP, code)
        }

        return if (spamSignals.containsMatchIn(body)) {
            SmsClassification(SmsMessageCategory.SPAM)
        } else {
            SmsClassification(SmsMessageCategory.REGULAR)
        }
    }

    fun extractOtpCode(body: String): String? {
        val contextMatches = otpContext.findAll(body).toList()
        if (contextMatches.isEmpty()) return null

        return candidateCode.findAll(body)
            .filter { match -> match.value.any(Char::isDigit) }
            .mapNotNull { codeMatch ->
                val distance = contextMatches.minOf { contextMatch ->
                    when {
                        codeMatch.range.last < contextMatch.range.first ->
                            contextMatch.range.first - codeMatch.range.last - 1
                        contextMatch.range.last < codeMatch.range.first ->
                            codeMatch.range.first - contextMatch.range.last - 1
                        else -> 0
                    }
                }
                if (distance <= MAX_CONTEXT_DISTANCE) codeMatch to distance else null
            }
            .minByOrNull { it.second }
            ?.first
            ?.value
    }

    private const val MAX_CONTEXT_DISTANCE = 80
}
