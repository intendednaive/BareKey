package com.example.barekeys

object Telex {
    private val table = listOf("aáàảãạ", "ăắằẳẵặ", "âấầẩẫậ", "eéèẻẽẹ", "êếềểễệ", "iíìỉĩị",
        "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ", "uúùủũụ", "ưứừửữự", "yýỳỷỹỵ")
    private fun row(c: Char) = table.find { c in it }

    private val syllable = Regex("(ngh|ng|nh|ch|gh|gi|kh|ph|th|tr|qu|[bcdđghklmnpqrstvx])?[aăâeêioôơuưy]{0,3}(ng|nh|ch|[cmnpt])?")

    // Returns the whole word after typing key
    fun type(word: String, key: Char): String {
        val upper = word.map { it.isUpperCase() }
        var tone = 0
        var w = word.lowercase().map { c ->
            val r = row(c)
            if (r == null) c else { if (r.indexOf(c) > 0) tone = r.indexOf(c); r[0] }
        }.joinToString("")
        val k = key.lowercaseChar()
        var add = true
        // leave English and other non-Vietnamese words alone
        if (w.isNotEmpty() && !syllable.matches(w)) return word + key
        val toneKey = "zsfrxj".indexOf(k)
        val hasVowel = w.any { row(it) != null }
        if (toneKey >= 0 && hasVowel && !(toneKey == 0 && tone == 0)) {
            if (tone == toneKey && toneKey != 0) tone = 0 else { tone = toneKey; add = false }
        } else if (k == 'd' && w.startsWith("d")) { w = "đ" + w.drop(1); add = false }
        else if (k == 'd' && w.startsWith("đ")) w = "d" + w.drop(1)
        else if (k in "aeo") {
            val hat = "âêô"["aeo".indexOf(k)]
            val i = w.indexOfLast { it == k || it == hat }
            if (i >= 0 && w.substring(i + 1).all { it in "cmnptghiuyo" }) {
                if (w[i] == k) { w = w.replaceRange(i, i + 1, hat.toString()); add = false }
                else w = w.replaceRange(i, i + 1, k.toString())
            }
        } else if (k == 'w') {
            val uo = w.indexOf("uo")
            val ua = w.indexOf("ua")
            val i = w.indexOfLast { it in "aou" }
            if (uo >= 0) { w = w.replaceRange(uo, uo + 2, if (w == "thuo" || w == "huo" || w == "quo") "uơ" else "ươ").toString(); add = false }
            else if (ua >= 0 && !w.startsWith("qua")) { w = w.replaceRange(ua, ua + 1, "ư"); add = false }
            else if (i >= 0) { w = w.replaceRange(i, i + 1, "ăơư"["aou".indexOf(w[i])].toString()); add = false }
            else if (w.any { it in "ăơư" }) w = w.replace('ă', 'a').replace('ơ', 'o').replace('ư', 'u')
            else if (w.isNotEmpty()) { w += "ư"; add = false }
        }
        if (add) w += k
        // "thuơ" followed by a final sound is really "thươ..."
        val open = w.indexOf("uơ")
        if (open >= 0 && open + 2 < w.length && !w.startsWith("qu")) w = w.replace("uơ", "ươ")
        if (tone > 0) w = place(w, tone)
        return w.mapIndexed { i, c ->
            if (upper.getOrElse(i) { key.isUpperCase() }) c.uppercaseChar() else c
        }.joinToString("")
    }

    private fun place(w: String, tone: Int): String {
        var start = w.indexOfFirst { row(it) != null }
        if (start < 0) return w
        if ((w.startsWith("qu") || w.startsWith("gi")) && w.length > 2 && row(w[2]) != null) start = 2
        var end = start
        while (end < w.length && row(w[end]) != null) end++
        val marked = (start until end).lastOrNull { w[it] in "ăâêôơư" }
        val i = marked ?: when {
            end - start == 1 -> start
            end < w.length -> end - 1
            end - start == 3 -> start + 1
            else -> start
        }
        return w.replaceRange(i, i + 1, row(w[i])!![tone].toString())
    }
}
