package com.afkanerd.deku.DefaultSMS.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmsClassifierTest {
    @Test
    fun extractsOtpFollowingOtpKeyword() {
        val result = SmsClassifier.classify("Your OTP is 7153. Never share it.")

        assertEquals(SmsMessageCategory.OTP, result.category)
        assertEquals("7153", result.otpCode)
    }

    @Test
    fun extractsOtpBeforeVerificationKeyword() {
        val result = SmsClassifier.classify("166920 is your verification code.")

        assertEquals(SmsMessageCategory.OTP, result.category)
        assertEquals("166920", result.otpCode)
    }

    @Test
    fun extractsSecurityCodes() {
        val result = SmsClassifier.classify("Your security code is 354782.")

        assertEquals(SmsMessageCategory.OTP, result.category)
        assertEquals("354782", result.otpCode)
    }

    @Test
    fun doesNotClassifyUnrelatedNumbersAsOtp() {
        val result = SmsClassifier.classify("Your order number is 123456.")

        assertEquals(SmsMessageCategory.REGULAR, result.category)
        assertNull(result.otpCode)
    }

    @Test
    fun classifiesStrongSpamSignalsWithoutBlockingTheMessage() {
        val result = SmsClassifier.classify("You are a lottery winner. Claim your prize now!")

        assertEquals(SmsMessageCategory.SPAM, result.category)
        assertNull(result.otpCode)
    }
}
