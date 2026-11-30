package com.amritsanjeev.yt2mp3

import org.json.JSONObject

/** Details about a video, as reported by yt-dlp. */
data class VideoInfo(
    val title: String,
    val channel: String?,
    /** Length in seconds. */
    val duration: Long?,
    val viewCount: Long?,
    val likeCount: Long?,
    /** Upload date as YYYY-MM-DD. */
    val uploadDate: String?,
    val thumbnail: String?,
) {
    companion object {
        /** Reads the output of `yt-dlp --dump-json`. */
        fun parse(json: String): VideoInfo {
            val obj = JSONObject(json)
            fun text(key: String): String? =
                obj.optString(key, "").takeIf { it.isNotEmpty() && !obj.isNull(key) }
            fun number(key: String): Long? =
                if (obj.isNull(key) || !obj.has(key)) null
                else obj.optDouble(key).takeUnless { it.isNaN() }?.toLong()

            // The default thumbnail is often WebP; YouTube's hqdefault.jpg is
            // available for every video and loads faster.
            val id = text("id")
            val thumbnail = if (obj.optString("extractor_key") == "Youtube" && id != null) {
                "https://i.ytimg.com/vi/$id/hqdefault.jpg"
            } else {
                text("thumbnail")
            }

            val uploadDate = text("upload_date")?.let { d ->
                if (d.length == 8 && d.all(Char::isDigit)) {
                    "${d.substring(0, 4)}-${d.substring(4, 6)}-${d.substring(6, 8)}"
                } else {
                    d
                }
            }

            return VideoInfo(
                title = text("title") ?: "(untitled)",
                channel = text("channel") ?: text("uploader"),
                duration = number("duration"),
                viewCount = number("view_count"),
                likeCount = number("like_count"),
                uploadDate = uploadDate,
                thumbnail = thumbnail,
            )
        }
    }
}
