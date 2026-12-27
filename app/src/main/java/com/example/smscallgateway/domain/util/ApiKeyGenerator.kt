package com.example.smscallgateway.domain.util

import java.security.SecureRandom

object ApiKeyGenerator {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
    private val secureRandom = SecureRandom()

    fun generate(length: Int = 32, prefix: String = "sgw_"): String {
        val sb = StringBuilder(prefix.length + length)
        sb.append(prefix)
        repeat(length) {
            sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }
}
