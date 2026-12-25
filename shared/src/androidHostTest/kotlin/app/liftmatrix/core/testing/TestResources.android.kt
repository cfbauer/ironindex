package app.liftmatrix.core.testing

actual fun readTestResource(path: String): String {
    val stream = checkNotNull(Thread.currentThread().contextClassLoader?.getResourceAsStream(path)) {
        "No test resource $path"
    }
    return stream.bufferedReader().use { it.readText() }
}
