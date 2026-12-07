package com.nazim.banglavoicekeyboard.engine

object AutoPunctuator {

    fun apply(rawText: String, mode: String, enabled: Boolean): String {
        var t = rawText.trim()
        if (t.isEmpty()) return ""

        t = t
            .replace(Regex("\\s+(দাঁড়ি|দাড়ি|dari)\\b", RegexOption.IGNORE_CASE), "।")
            .replace(Regex("\\s+(কমা|comma)\\b", RegexOption.IGNORE_CASE), ",")
            .replace(Regex("\\s+(ফুল স্টপ|full stop|period)\\b", RegexOption.IGNORE_CASE), ".")
            .replace(Regex("\\s+(প্রশ্নবোধক|question mark)\\b", RegexOption.IGNORE_CASE), "?")
            .replace(Regex("\\s+(নতুন লাইন|new line)\\b", RegexOption.IGNORE_CASE), "\n")

        if (!enabled) return t

        if (mode == "en") {
            t = t.replace(Regex("\\s+(but|however|so|because)\\b", RegexOption.IGNORE_CASE)) { ", " + it.groupValues[1] }
            t = t.replace(Regex("^(hello|hi|hey|yes|no|okay|ok|well|please|thanks|thank you)\\s+", RegexOption.IGNORE_CASE)) {
                it.groupValues[1] + ", "
            }
            t = t.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            if (!t.endsWith(".") && !t.endsWith("?") && !t.endsWith("!")) {
                val isQ = Regex("^(who|what|where|when|why|how|is|are|am|do|does|did|can|could|will|would|have|has)\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn(t)
                t += if (isQ) "?" else "."
            }
            return t
        }

        t = t.replace(Regex("^(আসসালামু আলাইকুম|হ্যালো|হাই|জ্বি|হ্যাঁ|না|ধন্যবাদ|শুনুন|দেখুন|ভাই)\\s+")) {
            it.groupValues[1] + ", "
        }
        t = t.replace(Regex("\\s+(কিন্তু|তবে|এবং|তাই|কারণ|অথবা|তাহলে|যেমন|আর)\\s+")) {
            ", " + it.groupValues[1] + " "
        }
        t = t.replace(Regex(",\\s*,"), ",")

        if (!t.endsWith("।") && !t.endsWith(".") && !t.endsWith("?") && !t.endsWith("!")) {
            val isQ = Regex("(কি|কী|কেমন|কবে|কোথায়|কোথায়|কেন|কত|কোন|কে|কার|আছেন|আছো|যাবেন|পারবেন)(\\s|$)")
                .containsMatchIn(t)
            t += if (isQ) "?" else "।"
        }
        return t
    }
}
