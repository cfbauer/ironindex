package app.liftmatrix.core.testing

import java.util.Locale

actual fun <T> withDefaultLocale(languageTag: String, block: () -> T): T {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.forLanguageTag(languageTag))
    try {
        return block()
    } finally {
        Locale.setDefault(previous)
    }
}
