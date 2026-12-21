package com.example.jarvis

import java.util.Locale

object Sk {
    private val devaMap = mapOf(
        'क' to "k", 'ख' to "k", 'ग' to "g", 'घ' to "g", 'ङ' to "n",
        'च' to "k", 'छ' to "k", 'ज' to "j", 'झ' to "j", 'ञ' to "n",
        'ट' to "t", 'ठ' to "t", 'ड' to "d", 'ढ' to "d", 'ण' to "n",
        'त' to "t", 'थ' to "t", 'द' to "d", 'ध' to "d", 'न' to "n",
        'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "b", 'म' to "m",
        'र' to "r", 'ल' to "l", 'व' to "w", 'श' to "s", 'ष' to "s", 'स' to "s",
        'ं' to "n",
        '\u0958' to "k", '\u0959' to "k", '\u095A' to "g", '\u095B' to "j",
        '\u095C' to "d", '\u095D' to "d", '\u095E' to "f"
    )

    fun skeleton(s: String): String {
        val low = s.lowercase(Locale.ROOT).replace("ph", "f").replace("x", "ks")
        val sb = StringBuilder()
        for (ch in low) {
            val m: String? = when {
                ch in 'a'..'z' -> when (ch) {
                    'a', 'e', 'i', 'o', 'u', 'y', 'h' -> null
                    'c', 'q' -> "k"
                    'v' -> "w"
                    'z' -> "j"
                    else -> ch.toString()
                }
                else -> devaMap[ch]
            }
            if (m != null) sb.append(m)
        }
        return sb.toString().replace(Regex("(.)\\1+"), "\$1")
    }
}
