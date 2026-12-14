package com.vanago.alertdot.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RuleBasedAlertParserTest {
    private val parser = RuleBasedAlertParser(ParserRules())

    private fun check(text: String, level: AlertLevel, type: String?) =
        assertEquals(text, ParsedAlert(level, type), parser.parse(text))

    @Test
    fun `kyiv digital notifications`() {
        check("🔴 21:41 повітряна тривога — Ракетна загроза в місті.", AlertLevel.RED, "Ракетна")
        check("🔴 21:42 нова загроза — Ракетна загроза в місті.", AlertLevel.RED, "Ракетна")
        check("🟡 22:45 нова загроза — Дронова атака на місто.", AlertLevel.YELLOW, "Дронова")
        check("🔴 18:50 нова загроза — Масована атака дронів на місто.", AlertLevel.RED, "Дронова")
        check("🟢 23:11 відбій тривоги — Небезпека тривала 1 годину 29 хвилин.", AlertLevel.GREEN, null)
    }

    @Test
    fun `without emoji words decide, unclear threat is red`() {
        check("нова загроза — Дронова атака на місто.", AlertLevel.RED, "Дронова")
        check("відбій тривоги — Небезпека тривала 3 хвилини.", AlertLevel.GREEN, null)
    }

    @Test
    fun `until the all clear stays red`() {
        check("Повітряна тривога — Залишайтеся в укритті до відбою", AlertLevel.RED, "Повітряна тривога")
    }

    @Test
    fun `threat type by word stem, most dangerous first`() {
        check("Повітряна тривога — загроза балістики", AlertLevel.RED, "Ракетна")
        check("Повітряна тривога — ракетна, дронова загроза", AlertLevel.RED, "Ракетна")
        check("Повітряна тривога — загроза застосування КАБ", AlertLevel.RED, "КАБи")
        check("Повітряна тривога — активність тактичної авіації", AlertLevel.RED, "Авіаційна")
        check("Тривога — артилерійський обстріл", AlertLevel.RED, "Артилерійська")
    }

    @Test
    fun `unrelated text is ignored`() {
        assertNull(parser.parse("Паркування — оплачено до 18:00"))
        assertNull(parser.parse(""))
    }

    @Test
    fun `matching is case insensitive`() {
        assertEquals(ParsedAlert(AlertLevel.YELLOW, "Дронова"), parser.parse("🟡 НОВА ЗАГРОЗА — ДРОНОВА АТАКА"))
    }

    @Test
    fun `emoji variation selector does not matter`() {
        val rules = ParserRules(
            levelRules = listOf(LevelRule(AlertLevel.RED, listOf("⚔"))),
            types = listOf(AlertTypeDef("Бої", listOf("⚔️"))),
        )
        val p = RuleBasedAlertParser(rules)
        assertEquals(ParsedAlert(AlertLevel.RED, "Бої"), p.parse("⚔️ urban"))
        assertEquals(ParsedAlert(AlertLevel.RED, "Бої"), p.parse("⚔ urban"))
    }

    @Test
    fun `yellow wins over red when both match`() {
        assertEquals(AlertLevel.YELLOW, parser.parse("🟡 небезпека 🔴")?.level)
    }

    @Test
    fun `green checked before red regardless of rule list order`() {
        val rules = ParserRules(
            levelRules = listOf(
                LevelRule(AlertLevel.RED, listOf("тривога")),
                LevelRule(AlertLevel.GREEN, listOf("відбій")),
            ),
        )
        assertEquals(AlertLevel.GREEN, RuleBasedAlertParser(rules).parse("Відбій: повітряна тривога")?.level)
    }

    @Test
    fun `custom rules and no type match`() {
        val rules = ParserRules(
            levelRules = listOf(LevelRule(AlertLevel.RED, listOf("🔴"))),
            types = listOf(AlertTypeDef("Ракетна", listOf("ракета"))),
        )
        assertEquals(ParsedAlert(AlertLevel.RED, null), RuleBasedAlertParser(rules).parse("🔴 Невідома загроза"))
    }

    @Test
    fun `blank keywords never match`() {
        val rules = ParserRules(levelRules = listOf(LevelRule(AlertLevel.RED, listOf("", "  "))))
        assertNull(RuleBasedAlertParser(rules).parse("anything"))
    }

    @Test
    fun `green keeps type when option disabled`() {
        val p = RuleBasedAlertParser(ParserRules(clearTypeOnGreen = false))
        assertEquals(ParsedAlert(AlertLevel.GREEN, "Дронова"), p.parse("Відбій дронової небезпеки"))
    }
}
