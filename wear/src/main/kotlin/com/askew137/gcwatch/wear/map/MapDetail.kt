package com.askew137.gcwatch.wear.map

import java.util.regex.Pattern

/**
 * Fits a render theme to the settings by changing its XML; what is not in the theme costs nothing to draw:
 * leaves house numbers out, and puts our points of interest ([PoiType.rules]) in place of the theme's own.
 *
 * With points of interest shown, names along streets and streams do not compete with them for space: the
 * library keeps labels apart by their bounding boxes, and that of a slanting street name is so large that
 * it made nearby icons disappear. Names of places and landscape go before icons.
 */
object MapDetail {

    private val TOKEN =
        Pattern.compile("<!--.*?-->|<(/?)(rule|symbol|caption|pathText)\\b([^>]*?)(/?)>", Pattern.DOTALL)
    private val KEY = Regex("\\bk=\"([^\"]*)\"")

    private const val END = "</rendertheme>"
    private const val PRIORITY = "priority="
    private const val DISPLAY = "display="
    private const val SYMBOL = "symbol-id="

    /** [pois]: the rules for points of interest; null = none are shown. */
    fun apply(theme: String, houseNumbers: Boolean, pois: String?): String {
        val rules = ArrayDeque<List<String>>() // the keys of the rules around
        val result = theme.replaceEach(TOKEN) { token ->
            val text = token.group()
            val tag = token.group(2) ?: return@replaceEach text // a comment
            val closing = token.group(1).orEmpty()
            val attributes = token.group(3).orEmpty()
            val selfClosing = token.group(4).orEmpty()
            val key = KEY.find(attributes)?.groupValues?.get(1).orEmpty()
            when {
                tag == "rule" -> {
                    if (closing.isNotEmpty()) rules.removeLast()
                    else if (selfClosing.isEmpty()) {
                        rules.addLast(key.split('|'))
                    }
                    text
                }
                tag == "pathText" && pois != null && key == "name" && DISPLAY !in attributes ->
                    "<pathText display=\"always\"$attributes$selfClosing>"
                tag == "caption" && key == "addr:housenumber" -> if (houseNumbers) text else ""
                tag == "symbol" -> if (isLandscape(rules)) "<symbol priority=\"10\"$attributes$selfClosing>" else ""
                // The name of a point of interest next to its icon, neither of which is drawn by this theme.
                tag == "caption" && SYMBOL in attributes && !isLandscape(rules) -> ""
                tag == "caption" && pois != null && PRIORITY !in attributes && isLandscape(rules) ->
                    "<caption priority=\"20\"$attributes$selfClosing>"
                else -> text
            }
        }
        val end = result.lastIndexOf(END)
        return result.substring(0, end) + pois.orEmpty() + result.substring(end)
    }

    /** The outermost rule that says what the thing is decides. */
    private fun isLandscape(rules: List<List<String>>): Boolean =
        rules.firstOrNull { keys -> keys.any { it in LANDSCAPE || it in PoiType.KEYS } }?.any { it in LANDSCAPE } == true
}
