package io.github.realmrlogan.treehouse

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Downloads from the internet. Call it off the main thread. */
object Web {
    /** The start of the answer. Closing it ends the connection. */
    @Throws(IOException::class)
    fun open(address: String): InputStream = (URL(address).openConnection() as HttpURLConnection).run {
        connectTimeout = 20_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "Treehouse")
        if (responseCode != HttpURLConnection.HTTP_OK) {
            disconnect()
            throw IOException("Answer $responseCode")
        }
        inputStream
    }

    /** Copies [input] to [file] and returns its SHA-256. Fails as soon as there is more than [size] bytes. */
    @Throws(IOException::class)
    fun save(input: InputStream, file: File, size: Long, progress: (Int) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0L
        var shown = -1
        file.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                done += count
                if (done > size) throw IOException("More than the expected $size bytes")
                digest.update(buffer, 0, count)
                output.write(buffer, 0, count)
                val percent = (done * 100 / size).toInt()
                if (percent != shown) progress(percent)
                shown = percent
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
