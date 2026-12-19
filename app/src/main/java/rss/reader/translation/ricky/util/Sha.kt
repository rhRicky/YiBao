package rss.reader.translation.ricky.util

import java.security.MessageDigest

object Sha {
    fun hex256(vararg parts: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        for (p in parts) md.update(p.toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
