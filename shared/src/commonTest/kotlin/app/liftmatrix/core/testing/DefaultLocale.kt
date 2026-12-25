package app.liftmatrix.core.testing

/** Runs [block] with the platform's default locale set to [languageTag] (for example `de-DE`), then restores it. */
expect fun <T> withDefaultLocale(languageTag: String, block: () -> T): T
