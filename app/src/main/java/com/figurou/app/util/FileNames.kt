package com.figurou.app.util

object FileNames {

    private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")

    /** Tira os caracteres que o Android não aceita em nome de arquivo e limita o tamanho. */
    fun sanitize(raw: String, maxLen: Int = 100): String =
        raw.replace(ILLEGAL, "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
            .take(maxLen)
            .trim()
}
