package com.logicfolio.app.ui

import java.util.Locale

/**
 * UI-layer localizer for `:engine` status lines and preset titles across all 8 app locales
 * (EN, RU, DE, ES, FR, PT-BR, AR, ZH-Hans) so Russian/localized chrome never leaks English
 * labels like "Marked: 0 / 10" or "9x9, 10 mines".
 */
internal object EngineTextLocalizer {

    private val markedRe = Regex("""^Marked:\s*(\d+)\s*/\s*(\d+)(.*)$""")
    private val floodMovesRe = Regex("""^(COMPLETED!\s*|FAILED!\s*|Auto-solved\.\s*|Auto-solver used\.\s*)?(\d+)\s*/\s*(\d+)\s*moves$""")
    private val simpleMovesRe = Regex("""^(COMPLETED!\s*|Auto-solved\.\s*)?Moves:\s*(\d+)(.*)$""")
    private val activeWrappedRe = Regex("""^Active:\s*(\d+)\s*/\s*(\d+)(.*)$""")
    private val remainingCluesRe = Regex("""^Clues left:\s*(\d+)$""")
    private val gemsRe = Regex("""^(DEAD!\s*|COMPLETED!\s*|Auto-solved\.\s*)?Gems:\s*(\d+)(.*)$""")
    private val scoreRe = Regex("""^(COMPLETED!\s*|GAME OVER!\s*)?Score:\s*(\d+)(.*)$""")
    private val standaloneRe = Regex("""^(COMPLETED!|DEAD!|FAILED!|Auto-solved\.|Auto-solver used\.)$""")
    private val minesPresetRe = Regex("""(\d+)\s+mines\b""", RegexOption.IGNORE_CASE)
    private val coloursPresetRe = Regex("""(\d+)\s+colou?rs\b""", RegexOption.IGNORE_CASE)

    fun localizeStatus(raw: String, locale: Locale): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val lang = locale.language.lowercase(Locale.ROOT)
        if (lang == "en") return trimmed

        if (trimmed == "Auto solved") return localizePrefix("Auto-solved.", lang)
        remainingCluesRe.matchEntire(trimmed)?.let { m ->
            val label = when (lang) {
                "ru" -> "Осталось чисел"
                "de" -> "Übrige Zahlen"
                "es" -> "Números restantes"
                "fr" -> "Nombres restants"
                "pt" -> "Números restantes"
                "ar" -> "الأرقام المتبقية"
                "zh" -> "剩余数字"
                else -> return trimmed
            }
            return "$label: ${m.groupValues[1]}"
        }

        markedRe.matchEntire(trimmed)?.let { m ->
            val word = when (lang) {
                "ru" -> "Флаги"
                "de" -> "Markiert"
                "es" -> "Marcadas"
                "fr" -> "Marquées"
                "pt" -> "Marcadas"
                "ar" -> "معلَّم"
                "zh" -> "已标记"
                else -> "Marked"
            }
            return "$word: ${m.groupValues[1]} / ${m.groupValues[2]}${m.groupValues[3]}"
        }

        floodMovesRe.matchEntire(trimmed)?.let { m ->
            val prefix = localizePrefix(m.groupValues[1].trim(), lang)
            val word = movesWord(lang)
            val core = "${m.groupValues[2]} / ${m.groupValues[3]} $word"
            return if (prefix.isEmpty()) core else "$prefix $core"
        }

        simpleMovesRe.matchEntire(trimmed)?.let { m ->
            val prefix = localizePrefix(m.groupValues[1].trim(), lang)
            val word = movesLabel(lang)
            val core = "$word: ${m.groupValues[2]}${m.groupValues[3]}"
            return if (prefix.isEmpty()) core else "$prefix $core"
        }

        activeWrappedRe.matchEntire(trimmed)?.let { m ->
            val word = when (lang) {
                "ru" -> "Запитано"
                "de" -> "Aktiv"
                "es" -> "Activos"
                "fr" -> "Actifs"
                "pt" -> "Ativos"
                "ar" -> "نشط"
                "zh" -> "已连通"
                else -> "Active"
            }
            return "$word: ${m.groupValues[1]} / ${m.groupValues[2]}${m.groupValues[3]}"
        }

        gemsRe.matchEntire(trimmed)?.let { m ->
            val prefix = localizePrefix(m.groupValues[1].trim(), lang)
            val word = when (lang) {
                "ru" -> "Самоцветы"
                "de" -> "Juwelen"
                "es" -> "Gemas"
                "fr" -> "Gemmes"
                "pt" -> "Gemas"
                "ar" -> "جواهر"
                "zh" -> "宝石"
                else -> "Gems"
            }
            val core = "$word: ${m.groupValues[2]}${m.groupValues[3]}"
            return if (prefix.isEmpty()) core else "$prefix $core"
        }

        scoreRe.matchEntire(trimmed)?.let { m ->
            val prefix = localizePrefix(m.groupValues[1].trim(), lang)
            val word = when (lang) {
                "ru" -> "Счёт"
                "de" -> "Punkte"
                "es" -> "Puntos"
                "fr" -> "Score"
                "pt" -> "Pontos"
                "ar" -> "النتيجة"
                "zh" -> "得分"
                else -> "Score"
            }
            val core = "$word: ${m.groupValues[2]}${m.groupValues[3]}"
            return if (prefix.isEmpty()) core else "$prefix $core"
        }

        standaloneRe.matchEntire(trimmed)?.let { m ->
            return localizePrefix(m.groupValues[1], lang)
        }

        return trimmed
    }

    fun localizePreset(raw: String, locale: Locale): String {
        if (raw.isEmpty()) return ""
        val lang = locale.language.lowercase(Locale.ROOT)
        if (lang == "en") return raw

        var out = minesPresetRe.replace(raw) { m ->
            val unit = when (lang) {
                "ru" -> "мин"
                "de" -> "Minen"
                "es" -> "minas"
                "fr" -> "mines"
                "pt" -> "minas"
                "ar" -> "لغم"
                "zh" -> "雷"
                else -> "mines"
            }
            "${m.groupValues[1]} $unit"
        }
        out = coloursPresetRe.replace(out) { m ->
            val unit = when (lang) {
                "ru" -> "цв."
                "de" -> "Farben"
                "es" -> "colores"
                "fr" -> "couleurs"
                "pt" -> "cores"
                "ar" -> "ألوان"
                "zh" -> "色"
                else -> "colours"
            }
            "${m.groupValues[1]} $unit"
        }
        val replacements = difficultyWords(lang)
        for ((en, loc) in replacements) {
            out = out.replace(Regex("""\b${Regex.escape(en)}\b"""), loc)
        }
        return out
    }

    private fun localizePrefix(prefix: String, lang: String): String = when {
        prefix.startsWith("COMPLETED") -> when (lang) {
            "ru" -> "Решено!"
            "de" -> "Gelöst!"
            "es" -> "¡Resuelto!"
            "fr" -> "Résolu !"
            "pt" -> "Resolvido!"
            "ar" -> "مكتمل!"
            "zh" -> "已完成！"
            else -> prefix
        }
        prefix.startsWith("DEAD") || prefix.startsWith("GAME OVER") -> when (lang) {
            "ru" -> "Конец игры."
            "de" -> "Spiel vorbei."
            "es" -> "Fin del juego."
            "fr" -> "Partie terminée."
            "pt" -> "Fim de jogo."
            "ar" -> "انتهت اللعبة."
            "zh" -> "游戏结束。"
            else -> prefix
        }
        prefix.startsWith("FAILED") -> when (lang) {
            "ru" -> "Ходы кончились."
            "de" -> "Fehlgeschlagen."
            "es" -> "Sin movimientos."
            "fr" -> "Échec."
            "pt" -> "Sem jogadas."
            "ar" -> "انتهت الحركات."
            "zh" -> "步数用尽。"
            else -> prefix
        }
        prefix.startsWith("Auto-solv") -> when (lang) {
            "ru" -> "Решение показано."
            "de" -> "Gelöst."
            "es" -> "Solución."
            "fr" -> "Solution."
            "pt" -> "Solução."
            "ar" -> "تم الحل."
            "zh" -> "已解答。"
            else -> prefix
        }
        else -> prefix
    }

    private fun movesWord(lang: String): String = when (lang) {
        "ru" -> "ходов"
        "de" -> "Züge"
        "es" -> "pasos"
        "fr" -> "coups"
        "pt" -> "jogadas"
        "ar" -> "حركة"
        "zh" -> "步"
        else -> "moves"
    }

    private fun movesLabel(lang: String): String = when (lang) {
        "ru" -> "Ходы"
        "de" -> "Züge"
        "es" -> "Pasos"
        "fr" -> "Coups"
        "pt" -> "Jogadas"
        "ar" -> "الحركات"
        "zh" -> "步数"
        else -> "Moves"
    }

    private fun difficultyWords(lang: String): List<Pair<String, String>> = when (lang) {
        "ru" -> listOf(
            "Easy" to "Лёгкий",
            "Normal" to "Средний",
            "Tricky" to "Хитрый",
            "Hard" to "Сложный",
            "Extreme" to "Экстрим",
            "Unreasonable" to "Макс.",
            "wrapping" to "тор",
            "Crosses" to "Кресты",
            "Random" to "Случ.",
        )
        "de" -> listOf(
            "Easy" to "Leicht",
            "Normal" to "Normal",
            "Tricky" to "Knifflig",
            "Hard" to "Schwer",
            "Extreme" to "Extrem",
            "Crosses" to "Kreuze",
        )
        "es" -> listOf(
            "Easy" to "Fácil",
            "Normal" to "Normal",
            "Tricky" to "Difícil",
            "Hard" to "Duro",
            "Extreme" to "Extremo",
        )
        "fr" -> listOf(
            "Easy" to "Facile",
            "Normal" to "Normal",
            "Tricky" to "Astucieux",
            "Hard" to "Difficile",
            "Extreme" to "Extrême",
        )
        "pt" -> listOf(
            "Easy" to "Fácil",
            "Normal" to "Normal",
            "Tricky" to "Difícil",
            "Hard" to "Pesado",
            "Extreme" to "Extremo",
        )
        "ar" -> listOf(
            "Easy" to "سهل",
            "Normal" to "عادي",
            "Tricky" to "متوسط",
            "Hard" to "صعب",
            "Extreme" to "فائق",
            "Crosses" to "تقاطع",
        )
        "zh" -> listOf(
            "Easy" to "简单",
            "Normal" to "普通",
            "Tricky" to "进阶",
            "Hard" to "困难",
            "Extreme" to "极限",
        )
        else -> emptyList()
    }
}
