package com.tradelogfa.presentation.components

internal fun String.toLocalizedIntOrNull(): Int? = trim().map { character ->
    when (character) {
        in '۰'..'۹' -> '0' + (character - '۰')
        in '٠'..'٩' -> '0' + (character - '٠')
        else -> character
    }
}.joinToString("").toIntOrNull()
