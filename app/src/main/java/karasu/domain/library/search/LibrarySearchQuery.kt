package karasu.domain.library.search

import eu.kanade.tachiyomi.source.model.SManga
import java.text.Normalizer
import java.util.Locale

/**
 * The library's search box, read as filters. Words stay plain text, as before; a word that names
 * a field filters on it, in Portuguese or English, with or without accents:
 *
 * - `status:andamento` (ongoing, completo, hiato, cancelado, licenciado, finalizado)
 * - `nãolidos>5`, `lidos<10`, `capítulos>=100`, `favoritos>0` (bookmarks)
 * - `gênero:ação`, `autor:oda`, `fonte:mangadex`, `tipo:manhwa`
 * - a leading `-` excludes: `-fonte:asura`, `-gênero:romance`
 * - quotes keep spaces: `autor:"eiichiro oda"`
 *
 * A word that looks like a field but isn't one (`xx:1`) is kept as plain text and reported in
 * [unknown], so the search bar can show it as a chip that matches nothing special.
 */
data class LibrarySearchQuery(
    val text: List<String>,
    val terms: List<Term>,
    val unknown: List<String>,
) {
    val isAdvanced: Boolean get() = terms.isNotEmpty()

    sealed interface Term {
        val negated: Boolean

        data class Text(val field: TextField, val value: String, override val negated: Boolean) : Term
        data class Count(val field: CountField, val op: Op, val value: Int, override val negated: Boolean) : Term
        data class Status(val statuses: Set<Int>, override val negated: Boolean) : Term
    }

    enum class TextField { GENRE, AUTHOR, SOURCE, TYPE, TITLE }
    enum class CountField { UNREAD, READ, CHAPTERS, BOOKMARKS }
    enum class Op { GT, GE, LT, LE, EQ }

    companion object {
        private val textFields = mapOf(
            "genero" to TextField.GENRE, "genre" to TextField.GENRE, "tag" to TextField.GENRE,
            "autor" to TextField.AUTHOR, "author" to TextField.AUTHOR, "artista" to TextField.AUTHOR,
            "fonte" to TextField.SOURCE, "source" to TextField.SOURCE,
            "tipo" to TextField.TYPE, "type" to TextField.TYPE,
            "titulo" to TextField.TITLE, "title" to TextField.TITLE,
        )
        private val countFields = mapOf(
            "naolidos" to CountField.UNREAD, "unread" to CountField.UNREAD, "novos" to CountField.UNREAD,
            "lidos" to CountField.READ, "read" to CountField.READ,
            "capitulos" to CountField.CHAPTERS, "caps" to CountField.CHAPTERS, "chapters" to CountField.CHAPTERS,
            "favoritos" to CountField.BOOKMARKS, "marcadores" to CountField.BOOKMARKS, "bookmarks" to CountField.BOOKMARKS,
        )
        private val statuses = mapOf(
            "andamento" to setOf(SManga.ONGOING), "lancando" to setOf(SManga.ONGOING),
            "ongoing" to setOf(SManga.ONGOING),
            "completo" to setOf(SManga.COMPLETED, SManga.PUBLISHING_FINISHED),
            "concluido" to setOf(SManga.COMPLETED, SManga.PUBLISHING_FINISHED),
            "completed" to setOf(SManga.COMPLETED, SManga.PUBLISHING_FINISHED),
            "finalizado" to setOf(SManga.PUBLISHING_FINISHED), "finished" to setOf(SManga.PUBLISHING_FINISHED),
            "hiato" to setOf(SManga.ON_HIATUS), "hiatus" to setOf(SManga.ON_HIATUS), "pausado" to setOf(SManga.ON_HIATUS),
            "cancelado" to setOf(SManga.CANCELLED), "cancelled" to setOf(SManga.CANCELLED),
            "licenciado" to setOf(SManga.LICENSED), "licensed" to setOf(SManga.LICENSED),
            "desconhecido" to setOf(SManga.UNKNOWN), "unknown" to setOf(SManga.UNKNOWN),
        )
        private val countPattern = Regex("^([a-z]+)(>=|<=|>|<|=|:)(\\d+)$")

        /** Lower case, no accents: "Gênero" and "genero" are the same word. */
        fun fold(value: String): String =
            Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")

        fun parse(input: String): LibrarySearchQuery {
            val text = mutableListOf<String>()
            val terms = mutableListOf<Term>()
            val unknown = mutableListOf<String>()
            for (raw in tokens(input)) {
                val negated = raw.startsWith("-") && raw.length > 1 && (':' in raw || '>' in raw || '<' in raw)
                val word = if (negated) raw.substring(1) else raw
                val folded = fold(word)
                val count = countPattern.find(folded)
                if (count != null) {
                    val field = countFields[count.groupValues[1]]
                    if (field != null) {
                        val op = when (count.groupValues[2]) {
                            ">" -> Op.GT
                            ">=" -> Op.GE
                            "<" -> Op.LT
                            "<=" -> Op.LE
                            else -> Op.EQ
                        }
                        terms += Term.Count(field, op, count.groupValues[3].toInt(), negated)
                        continue
                    }
                }
                val colon = word.indexOf(':')
                if (colon > 0 && colon < word.length - 1) {
                    val key = fold(word.substring(0, colon))
                    val value = word.substring(colon + 1).trim('"')
                    if (key == "status" || key == "estado") {
                        val found = statuses[fold(value)]
                        if (found != null) {
                            terms += Term.Status(found, negated)
                            continue
                        }
                    }
                    val field = textFields[key]
                    if (field != null && value.isNotBlank()) {
                        terms += Term.Text(field, value, negated)
                        continue
                    }
                    unknown += raw
                }
                text += raw
            }
            return LibrarySearchQuery(text, terms, unknown)
        }

        /** Splits on spaces, keeping quoted runs whole: `autor:"eiichiro oda"` is one token. */
        private fun tokens(input: String): List<String> {
            val out = mutableListOf<String>()
            val current = StringBuilder()
            var quoted = false
            for (c in input) {
                when {
                    c == '"' -> quoted = !quoted
                    c.isWhitespace() && !quoted -> {
                        if (current.isNotEmpty()) out += current.toString()
                        current.clear()
                    }
                    else -> current.append(c)
                }
            }
            if (current.isNotEmpty()) out += current.toString()
            return out
        }
    }
}

/** What a series offers to the search, so the rules can be checked without the database. */
data class SearchableSeries(
    val title: String,
    val author: String?,
    val artist: String?,
    val source: String,
    val genres: List<String>,
    val type: String?,
    val status: Int,
    val unread: Int,
    val read: Int,
    val chapters: Int,
    val bookmarks: Int,
)

/** True when [series] passes every field term of [query]. Plain words are the caller's. */
fun LibrarySearchQuery.matchesTerms(series: SearchableSeries): Boolean = terms.all { term ->
    val hit = when (term) {
        is LibrarySearchQuery.Term.Status -> series.status in term.statuses
        is LibrarySearchQuery.Term.Count -> {
            val actual = when (term.field) {
                LibrarySearchQuery.CountField.UNREAD -> series.unread
                LibrarySearchQuery.CountField.READ -> series.read
                LibrarySearchQuery.CountField.CHAPTERS -> series.chapters
                LibrarySearchQuery.CountField.BOOKMARKS -> series.bookmarks
            }
            when (term.op) {
                LibrarySearchQuery.Op.GT -> actual > term.value
                LibrarySearchQuery.Op.GE -> actual >= term.value
                LibrarySearchQuery.Op.LT -> actual < term.value
                LibrarySearchQuery.Op.LE -> actual <= term.value
                LibrarySearchQuery.Op.EQ -> actual == term.value
            }
        }
        is LibrarySearchQuery.Term.Text -> {
            val value = LibrarySearchQuery.fold(term.value)
            fun has(text: String?) = text != null && LibrarySearchQuery.fold(text).contains(value)
            when (term.field) {
                LibrarySearchQuery.TextField.GENRE -> series.genres.any { LibrarySearchQuery.fold(it.trim()) == value } ||
                    series.genres.any { has(it) }
                LibrarySearchQuery.TextField.AUTHOR -> has(series.author) || has(series.artist)
                LibrarySearchQuery.TextField.SOURCE -> has(series.source)
                LibrarySearchQuery.TextField.TYPE -> has(series.type)
                LibrarySearchQuery.TextField.TITLE -> has(series.title)
            }
        }
    }
    hit != term.negated
}
