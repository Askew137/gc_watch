package com.askew137.gcwatch.wear.map

import java.util.regex.Pattern

/**
 * Leaves house numbers and the icons of hidden [PoiGroup]s out of a render theme, by dropping the drawing
 * instructions from its XML; what is not in the theme costs nothing to draw. (Names of hidden points of
 * interest: [QuietMapStore].) Traffic lights are never drawn.
 *
 * With points of interest shown, names along streets and streams do not compete with them for space: the
 * library keeps labels apart by their bounding boxes, and that of a slanting street name is so large that
 * it made nearby icons disappear. Names of places and landscape go before icons.
 */
object MapDetail {

    private val TOKEN =
        Pattern.compile("<!--.*?-->|<(/?)(rule|symbol|caption|pathText)\\b([^>]*?)(/?)>", Pattern.DOTALL)
    private val KEY = Regex("\\bk=\"([^\"]*)\"")
    private val VALUE = Regex("\\bv=\"([^\"]*)\"")

    /** Icons that say nothing useful to a walker and only fill up the map. */
    private val NEVER = setOf("traffic_signals")

    private const val PRIORITY = "priority="
    private const val DISPLAY = "display="

    private class Rule(val keys: List<String>, val values: List<String>)

    fun apply(theme: String, houseNumbers: Boolean, hidden: Set<PoiGroup>): String {
        val icons = hidden.size < PoiGroup.entries.size
        val rules = ArrayDeque<Rule>()
        return theme.replaceEach(TOKEN) { token ->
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
                        rules.addLast(Rule(key.split('|'), VALUE.find(attributes)?.groupValues?.get(1).orEmpty().split('|')))
                    }
                    text
                }
                tag == "pathText" && icons && key == "name" && DISPLAY !in attributes ->
                    "<pathText display=\"always\"$attributes$selfClosing>"
                tag == "caption" && key == "addr:housenumber" -> if (houseNumbers) text else ""
                tag == "caption" && icons && PRIORITY !in attributes && isLandscape(rules) ->
                    "<caption priority=\"20\"$attributes$selfClosing>"
                tag == "symbol" -> when {
                    groupOf(rules) in hidden || rules.any { rule -> rule.values.any { it in NEVER } } -> ""
                    PRIORITY in attributes -> text // the style has its own order
                    else -> "<symbol priority=\"10\"$attributes$selfClosing>"
                }
                else -> text
            }
        }
    }

    /** The group of an icon: the innermost rule about a point of interest names it. */
    private fun groupOf(rules: List<Rule>): PoiGroup? {
        for (rule in rules.asReversed()) {
            for (key in rule.keys) rule.values.firstNotNullOfOrNull { PoiGroup.of(key, it) }?.let { return it }
        }
        return null
    }

    /** The outermost rule that says what the thing is decides. */
    private fun isLandscape(rules: List<Rule>): Boolean =
        rules.firstOrNull { rule -> rule.keys.any { it in LANDSCAPE || it in PoiGroup.KEYS } }
            ?.keys?.any { it in LANDSCAPE } == true
}
