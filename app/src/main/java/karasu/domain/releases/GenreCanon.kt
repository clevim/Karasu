package karasu.domain.releases

import java.text.Normalizer

/**
 * The AniList genre a library tag stands for, or null when it stands for none of them.
 *
 * Sources tag in their own language and with extras of their own ("Ação", "Shounen", "Male
 * Protagonist"), while the releases speak AniList's genres in English. Compared as plain lowercase
 * text, the two only ever met where a word is the same in both languages, like Drama and Romance,
 * which is why the year's booster kept offering those whatever the reader liked.
 */
fun canonicalGenre(tag: String): String? = GENRE_ALIASES[fold(tag)]

/** Lowercase, without accents, and with any run of punctuation as one space: "Sci-Fi" is "sci fi". */
private fun fold(text: String): String =
    Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        .replace(MARKS, "")
        .replace(SEPARATORS, " ")
        .trim()

private val MARKS = Regex("\\p{Mn}+")
private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

private val GENRE_ALIASES: Map<String, String> = buildMap {
    fun alias(genre: String, vararg names: String) {
        (names.toList() + genre).forEach { put(fold(it), genre) }
    }
    alias("Action", "Ação", "Acción", "Azione")
    alias("Adventure", "Aventura", "Aventure", "Avventura")
    alias("Comedy", "Comédia", "Comedia", "Comédie", "Commedia", "Humor")
    alias("Drama", "Drame", "Dramma")
    alias("Ecchi")
    alias("Fantasy", "Fantasia", "Fantasía", "Fantastique")
    alias("Horror", "Terror", "Horreur")
    alias("Mahou Shoujo", "Magical Girls", "Magical Girl", "Garota Mágica", "Garotas Mágicas", "Mahō Shōjo")
    alias("Mecha", "Mechas", "Robôs")
    alias("Music", "Música", "Musical", "Musique")
    alias("Mystery", "Mistério", "Misterio", "Mystère", "Mistero")
    alias("Psychological", "Psicológico", "Psychologique", "Psicologico")
    alias("Romance", "Romântico", "Romántico", "Romantique")
    alias("Sci-Fi", "Ficção Científica", "Ciencia Ficción", "Science Fiction", "Scifi", "Science-Fiction", "Fantascienza")
    alias("Slice of Life", "Vida Cotidiana", "Cotidiano", "Recorte de Vida", "Tranche de vie")
    alias("Sports", "Sport", "Esporte", "Esportes", "Deportes", "Deporte")
    alias("Supernatural", "Sobrenatural", "Surnaturel", "Soprannaturale")
    alias("Thriller", "Suspense")
}
