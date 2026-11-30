package com.amritsanjeev.yt2mp3

/** Formats seconds as m:ss, or h:mm:ss for an hour or more. */
fun formatDuration(secs: Long): String {
    val h = secs / 3600
    val m = secs / 60 % 60
    val s = secs % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Formats a number with thousands separators, e.g. 1234567 -> 1,234,567. */
fun formatCount(n: Long): String {
    val digits = n.toString()
    val out = StringBuilder(digits.length + digits.length / 3)
    for ((i, c) in digits.withIndex()) {
        if (i > 0 && (digits.length - i) % 3 == 0) out.append(',')
        out.append(c)
    }
    return out.toString()
}

/** Pulls the first web link out of shared text, e.g. "Title https://youtu.be/x". */
fun findLink(text: String): String? =
    Regex("""https?://\S+""").find(text)?.value
