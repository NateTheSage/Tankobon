package me.devsaki.hentoid.json.sources.pawchive

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import me.devsaki.hentoid.activities.sources.PAW_DOMAIN_FILTER
import java.net.URLEncoder

private const val SERVER = "https://file.$PAW_DOMAIN_FILTER"

@JsonClass(generateAdapter = true)
data class PawAttachment(
    //val server: String?,
    val name: String?,
    val path: String?,
    @Json(name = "preview_only")
    val isPreview: Boolean?,
    @Json(name = "temp_url")
    val tempUrl: String?
) {
    val encodedName: String
        get() = URLEncoder.encode(name ?: "Attachment", "UTF-8")

    val url: String
        get() = if (isPreview ?: false && tempUrl?.isNotEmpty() ?: false) tempUrl else "$SERVER/data${path}?f=$encodedName"

    val thumbUrl: String
        get() = "https://" + "img.$PAW_DOMAIN_FILTER/thumbnail/data/${path}".replace("//", "/")
}