package com.askew137.gcwatch.wear.map

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Replaces every match of [pattern] in a theme. Same result as [Regex.replace], which on Android copies the
 * whole text for every single match: that took seconds for a theme with its two thousand matches.
 */
internal inline fun String.replaceEach(pattern: Pattern, replacement: (Matcher) -> String): String {
    val matcher = pattern.matcher(this)
    val out = StringBuilder(length + length / 4)
    var copied = 0
    while (matcher.find()) {
        out.append(this, copied, matcher.start()).append(replacement(matcher))
        copied = matcher.end()
    }
    return out.append(this, copied, length).toString()
}
