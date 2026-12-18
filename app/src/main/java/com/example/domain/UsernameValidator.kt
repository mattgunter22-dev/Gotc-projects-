package com.example.domain

import java.security.spec.KeySpec
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Validates appropriate usernames (blocking profanity, slurs, and sexual references even with
 * leetspeak or separator obfuscation) and derives salted PBKDF2-HMAC-SHA256 claim tokens so
 * plaintext passwords are never stored in Firestore or logs.
 */
object UsernameValidator {

    private val VALID_USERNAME_REGEX = Regex("^[a-z][a-z0-9_.\\-]{2,31}$")

    private val RESERVED_USERNAMES = setOf(
        "admin", "admin_root", "administrator", "root", "system",
        "moderator", "mod", "staff", "support", "warledger", "owner"
    )

    // Normalized blocked root terms covering profanity, slurs, explicit anatomy, and sexual references
    private val BLOCKED_ROOTS = listOf(
        "fuck", "fuk", "fck", "phuck", "shit", "shyt", "bitch", "btch",
        "asshole", "arsehole", "bastard", "cunt", "dick", "dck", "cock",
        "pussy", "twat", "whore", "slut", "skank", "hoe", "thot",
        "nigger", "nigga", "faggot", "fag", "retard", "kike", "chink", "spic",
        "porn", "p0rn", "xxx", "nsfw", "hentai", "ecchi", "erotic",
        "sex", "sexy", "horny", "nude", "naked", "boob", "tits", "titty",
        "nipple", "penis", "vagina", "clit", "dildo", "vibrator", "buttplug",
        "orgasm", "masturbat", "jerkoff", "wank", "handjob", "blowjob",
        "rimjob", "footjob", "cum", "jizz", "semen", "sperm", "ejaculat",
        "anal", "sodomy", "bdsm", "fetish", "kink", "milf", "dilf", "gilf",
        "incest", "rape", "rapist", "molest", "pedophil", "pedo",
        "stripper", "escort", "prostitut", "hooker", "onlyfans",
        "boner", "erection", "schlong", "prick", "scrotum", "testicle",
        "ballsack", "deepthroat", "creampie", "gangbang", "threesome",
        "foursome", "bukkake", "cuck", "cuckold", "domme", "dominatrix",
        "seduce", "lustful", "kamasutra", "playboy", "brazzers", "pornhub",
        "xvideos", "xhamster", "redtube", "chaturbate", "camslut", "camgirl"
    )

    sealed interface ValidationResult {
        data class Valid(val normalized: String) : ValidationResult
        data class Invalid(val reason: String) : ValidationResult
    }

    fun normalize(raw: String): String = raw.trim().lowercase()

    fun validateUsername(raw: String): ValidationResult {
        val normalized = normalize(raw)
        if (normalized.length < 3 || normalized.length > 32) {
            return ValidationResult.Invalid("Username must be 3 to 32 characters.")
        }
        if (!VALID_USERNAME_REGEX.matches(normalized)) {
            return ValidationResult.Invalid("Start with a letter and use only letters, numbers, _, -, or .")
        }
        if (normalized in RESERVED_USERNAMES) {
            return ValidationResult.Invalid("That username is reserved. Please pick another.")
        }

        // Check both raw normalized and de-leetspeaked / separator-stripped forms
        val stripped = stripAndDeLeet(normalized)
        val squashed = squashRepeats(stripped)
        for (root in BLOCKED_ROOTS) {
            if (stripped.contains(root) || squashed.contains(root)) {
                return ValidationResult.Invalid(
                    "Please choose an appropriate username (no profanity or sexual references)."
                )
            }
        }
        return ValidationResult.Valid(normalized)
    }

    fun validatePassword(password: String): String? {
        if (password.length < 8) return "Password must be at least 8 characters."
        if (password.length > 72) return "Password must be 72 characters or fewer."
        if (password.isBlank()) return "Password cannot be blank."
        return null
    }

    /**
     * Derives a 64-character lowercase hex verification ticket using PBKDF2-HMAC-SHA256
     * (100,000 iterations, 256-bit key) bound to the normalized username.
     */
    fun computeClaimToken(normalizedUsername: String, password: String): String {
        val salt = "WarLedger::v1::$normalizedUsername".toByteArray(Charsets.UTF_8)
        val spec: KeySpec = PBEKeySpec(password.toCharArray(), salt, 100_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun stripAndDeLeet(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '0' -> sb.append('o')
                '1', '!' -> sb.append('i')
                '3' -> sb.append('e')
                '4', '@' -> sb.append('a')
                '5', '$' -> sb.append('s')
                '7' -> sb.append('t')
                '8' -> sb.append('b')
                '_', '-', '.', ' ' -> Unit
                else -> if (ch in 'a'..'z') sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun squashRepeats(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        var prev = '\u0000'
        for (ch in input) {
            if (ch != prev) {
                sb.append(ch)
                prev = ch
            }
        }
        return sb.toString()
    }
}
