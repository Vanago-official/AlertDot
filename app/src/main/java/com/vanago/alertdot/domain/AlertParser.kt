package com.vanago.alertdot.domain

import kotlinx.serialization.Serializable

data class ParsedAlert(val level: AlertLevel, val type: String?)

/** Turns a message text into an alert level and type. Returns null if the text is not an alert. */
fun interface AlertParser {
    fun parse(text: String): ParsedAlert?
}

@Serializable
data class LevelRule(val level: AlertLevel, val keywords: List<String>)

@Serializable
data class AlertTypeDef(val name: String, val keywords: List<String>)

@Serializable
data class ParserRules(
    /** Checked in list order; the first level with a matching keyword wins. */
    val levelRules: List<LevelRule> = DEFAULT_LEVEL_RULES,
    /** Checked in list order (= priority); the first type with a matching keyword wins. */
    val types: List<AlertTypeDef> = DEFAULT_TYPES,
    /** Green ("all clear") events never carry a type. */
    val clearTypeOnGreen: Boolean = true,
    /** Old saved settings lack this field and read as 0, which triggers a reset to the new defaults. */
    val defaultsVersion: Int = 0,
) {
    fun keywordsFor(level: AlertLevel): List<String> =
        levelRules.firstOrNull { it.level == level }?.keywords.orEmpty()

    companion object {
        /** Levels that can be produced by the parser, in check order. */
        val PARSED_LEVELS = listOf(AlertLevel.GREEN, AlertLevel.YELLOW, AlertLevel.RED)

        /**
         * Київ Цифровий notifications: the title carries a colored circle, the body the threat.
         *   "🔴 21:41 повітряна тривога — Ракетна загроза в місті."
         *   "🟡 22:45 нова загроза — Дронова атака на місто."
         *   "🔴 18:50 нова загроза — Масована атака дронів на місто."
         *   "🟢 23:11 відбій тривоги — Небезпека тривала 1 годину 29 хвилин."
         * The circle decides the level: "нова загроза" can be yellow or red. Words are a fallback
         * if the emoji is missing; an unclear threat is treated as red.
         */
        val DEFAULT_LEVEL_RULES = listOf(
            LevelRule(AlertLevel.GREEN, listOf("🟢", "відбій")),
            LevelRule(AlertLevel.YELLOW, listOf("🟡")),
            LevelRule(AlertLevel.RED, listOf("🔴", "тривога", "загроза")),
        )

        /** Ordered from most to least dangerous. Keywords are word stems to match any case ending. */
        val DEFAULT_TYPES = listOf(
            AlertTypeDef("Ядерна", listOf("ядерн")),
            AlertTypeDef("Хімічна", listOf("хімічн")),
            AlertTypeDef("Ракетна", listOf("ракет", "балісти")),
            AlertTypeDef("КАБи", listOf("КАБ", "авіабомб")),
            AlertTypeDef("Авіаційна", listOf("авіаці")),
            AlertTypeDef("Дронова", listOf("дрон", "БпЛА", "шахед")),
            AlertTypeDef("Артилерійська", listOf("артилер", "обстріл")),
            AlertTypeDef("Вуличні бої", listOf("вуличн")),
            AlertTypeDef("Повітряна тривога", listOf("повітрян")),
        )

        /** Bump when the defaults change in a way stored settings must pick up. */
        const val DEFAULTS_VERSION = 3
    }
}

/** Default parser: keyword / emoji rules configured by the user. Case-insensitive. */
class RuleBasedAlertParser(private val rules: ParserRules) : AlertParser {

    /**
     * A notification can hold several bot messages (one per line, oldest first).
     * The newest line that matches a level wins, so an older "🟢 All clear" or
     * "🔴 Red level" above a new "🟡 Yellow level" does not hide it.
     */
    override fun parse(text: String): ParsedAlert? =
        text.lines().asReversed().firstNotNullOfOrNull { parseLine(it) }

    private fun parseLine(text: String): ParsedAlert? {
        val haystack = normalize(text)
        if (haystack.isBlank()) return null

        val level = ParserRules.PARSED_LEVELS.firstOrNull { level ->
            rules.keywordsFor(level).any { matches(haystack, it) }
        } ?: return null

        val type = if (level == AlertLevel.GREEN && rules.clearTypeOnGreen) {
            null
        } else {
            rules.types.firstOrNull { t -> t.keywords.any { matches(haystack, it) } }?.name
        }
        return ParsedAlert(level, type)
    }

    private fun matches(haystack: String, keyword: String): Boolean {
        val k = normalize(keyword).trim()
        return k.isNotEmpty() && haystack.contains(k, ignoreCase = true)
    }

    companion object {
        /** Drops emoji variation selectors so "⚔" matches "⚔️". */
        fun normalize(s: String): String = s.replace("️", "").replace("︎", "")
    }
}
