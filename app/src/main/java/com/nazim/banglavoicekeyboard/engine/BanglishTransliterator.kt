package com.nazim.banglavoicekeyboard.engine

object BanglishTransliterator {

    private val charMap = mapOf(
        "ড়" to "r", "ঢ়" to "rh", "য়" to "y",
        "অ" to "o", "আ" to "a", "ই" to "i", "ঈ" to "ee", "উ" to "u", "ঊ" to "oo", "ঋ" to "ri",
        "এ" to "e", "ঐ" to "oi", "ও" to "o", "ঔ" to "ou",
        "া" to "a", "ি" to "i", "ী" to "ee", "ু" to "u", "ূ" to "oo", "ৃ" to "ri",
        "ে" to "e", "ৈ" to "oi", "ো" to "o", "ৌ" to "ou", "্" to "", "ং" to "ng", "ঃ" to "h", "ঁ" to "n",
        "ক" to "k", "খ" to "kh", "গ" to "g", "ঘ" to "gh", "ঙ" to "ng",
        "চ" to "ch", "ছ" to "chh", "জ" to "j", "ঝ" to "jh", "ঞ" to "n",
        "ট" to "t", "ঠ" to "th", "ড" to "d", "ঢ" to "dh", "ণ" to "n",
        "ত" to "t", "থ" to "th", "দ" to "d", "ধ" to "dh", "ন" to "n",
        "প" to "p", "ফ" to "f", "ব" to "b", "ভ" to "bh", "ম" to "m",
        "য" to "j", "র" to "r", "ল" to "l", "শ" to "sh", "ষ" to "sh", "স" to "s", "হ" to "h",
        "ৎ" to "t", "।" to "."
    )

    private val commonWords = mapOf(
        "আমি" to "Ami", "তুমি" to "tumi", "আপনি" to "apni", "কেমন" to "kemon",
        "আছেন" to "achen", "আছি" to "achi", "ভালো" to "bhalo", "ভাল" to "bhalo",
        "বাংলাদেশ" to "Bangladesh", "ধন্যবাদ" to "dhonnobad", "ভাই" to "bhai",
        "কাজ" to "kaj", "হচ্ছে" to "hoche", "আজকে" to "ajke", "আমার" to "amar",
        "এখন" to "ekhon", "কথা" to "kotha", "বলছি" to "bolchi", "সুন্দর" to "sundor",
        "কিন্তু" to "kintu", "এবং" to "ebong", "হ্যালো" to "Hello"
    )

    fun convert(banglaText: String): String {
        return banglaText.split(Regex("\\s+")).joinToString(" ") { raw ->
            val trailing = raw.takeLastWhile { it in listOf('।', '.', ',', '?', '!') }
            val core = raw.dropLast(trailing.length)
            val convertedCore = commonWords[core] ?: buildString {
                var i = 0
                while (i < core.length) {
                    if (i + 1 < core.length) {
                        val two = core.substring(i, i + 2)
                        val mappedTwo = charMap[two]
                        if (mappedTwo != null) {
                            append(mappedTwo)
                            i += 2
                            continue
                        }
                    }
                    val one = core.substring(i, i + 1)
                    append(charMap[one] ?: one)
                    i++
                }
            }
            val fixedTrailing = trailing.replace('।', '.')
            convertedCore + fixedTrailing
        }
    }
}
