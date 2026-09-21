package me.devsaki.hentoid.retrofit.sources

import android.text.TextUtils
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.devsaki.hentoid.json.sources.lrr.LRR_NS_RATING
import me.devsaki.hentoid.json.sources.lrr.LrrArchives
import me.devsaki.hentoid.json.sources.lrr.LrrCategories
import me.devsaki.hentoid.json.sources.lrr.LrrExtraction
import me.devsaki.hentoid.json.sources.lrr.LrrServerInfo
import me.devsaki.hentoid.json.sources.lrr.LrrSuccess
import me.devsaki.hentoid.util.Settings
import me.devsaki.hentoid.util.encode64
import me.devsaki.hentoid.util.network.OkHttpClientManager
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.PartMap
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import timber.log.Timber

// Lanraragi

object LrrServer {
    lateinit var api: Api
    private lateinit var endpoint: String
    val lrrCategoryIdCache: MutableMap<String, String> = LinkedHashMap()

    init {
        init()
    }

    // Must have a public init method to reset the connexion pool when updating DoH settings
    fun init() {
        endpoint = Settings.lrrEndpoint
        if (endpoint.startsWith("http")) endpoint += "/api/"
        else endpoint = "http://bogus.com/api/" // Make certain init doesn't crash

        api = Retrofit.Builder()
            .baseUrl(endpoint)
            .client(OkHttpClientManager.getInstance())
            .addConverterFactory(MoshiConverterFactory.create().asLenient())
            .build()
            .create(Api::class.java)
    }

    fun getDlLink(arcId: String): String {
        return "${endpoint}archives/$arcId/download"
    }

    interface Api {
        @GET("search")
        fun search(
            @QueryMap options: Map<String, String>,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrArchives>

        @GET("archives/{id}/files")
        fun extract(
            @Path("id") archiveId: String,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrExtraction>

        @GET("archives/{id}/metadata")
        fun getArchive(
            @Path("id") archiveId: String,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrArchives.LrrArchive>

        @GET("archives/{id}/categories")
        fun getArchiveCategories(
            @Path("id") archiveId: String,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrCategories>

        @PUT("archives/{id}/metadata")
        fun updateArchiveMeta(
            @Path("id") catId: String,
            // TODO Title
            @Query("tags") tags: String,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrSuccess>

        @GET("categories")
        fun getAllCategories(
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<List<LrrCategories.LrrCategory>>

        @GET("categories/{id}")
        fun getCategory(
            @Path("id") catId: String,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrCategories.LrrCategory>

        @PUT("categories/{id}/{archive}")
        fun addToCategory(
            @Path("id") catId: String,
            @Path("archive") archiveId: String,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrSuccess>

        @DELETE("categories/{id}/{archive}")
        fun removeFromCategory(
            @Path("id") catId: String,
            @Path("archive") archiveId: String,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrSuccess>

        @Multipart
        @PUT("categories")
        fun createCategory(
            @Part("name") name: RequestBody,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrSuccess>

        @Multipart
        @PUT("archives/upload")
        fun uploadArchive(
            @Part file: MultipartBody.Part,
//            @PartMap partMap : Map<String, RequestBody>,
            @Part("category_id") categoryId: RequestBody,
            @Part("tags") tags: RequestBody,
            @Part("title") title: RequestBody,
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrSuccess>

        @GET("info")
        fun info(
            @Header("Authorization") apiKey: String = formatApiKey()
        ): Call<LrrServerInfo>
    }

    // UTILS

    fun formatApiKey(): String {
        return "Bearer ${encode64(Settings.lrrApiKey, Base64.NO_WRAP)}"
    }

    suspend fun getLrrCategoryId(name: String): String = withContext(Dispatchers.IO) {
        if (lrrCategoryIdCache.containsKey(name)) return@withContext lrrCategoryIdCache[name]!!

        val catCall = api.getAllCategories()
        catCall.execute().let { response ->
            if (response.isSuccessful) {
                response.body()?.let { rb ->
                    rb.firstOrNull { it.name == name }?.let {
                        lrrCategoryIdCache[name] = it.id
                        return@withContext it.id
                    }
                }
            } else {
                Timber.w("LRR server failed when querying CategoryId @ ${Settings.lrrEndpoint}")
            }
        }
        return@withContext ""
    }

    suspend fun setLrrFavourite(arcId: String, targetState: Boolean) = withContext(Dispatchers.IO) {
        try {
            if (!targetState) {
                api.removeFromCategory(
                    getLrrCategoryId(Settings.lrrFavCat),
                    arcId
                ).execute()
            } else {
                api.addToCategory(
                    getLrrCategoryId(Settings.lrrFavCat),
                    arcId
                ).execute()
            }
        } catch (e: Exception) {
            Timber.w(e)
        }
    }

    suspend fun setLrrRating(arcId: String, rating: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            val archiveCall = api.getArchive(arcId)
            archiveCall.execute().let { response ->
                if (response.isSuccessful) {
                    response.body()?.let { rb ->
                        val tags = rb.tags
                            .split(',')
                            .map { it.trim() }
                            .filterNot { it.startsWith(LRR_NS_RATING) }
                            .toMutableList()
                        if (rating > 0)
                            tags.add("$LRR_NS_RATING:" + "⭐".repeat(rating))

                        val tagStr = TextUtils.join(", ", tags)
                        val updateCall = api.updateArchiveMeta(arcId, tagStr)
                        updateCall.execute().let { updR ->
                            if (updR.isSuccessful) {
                                updR.body()?.let { rb2 ->
                                    if (!rb2.isSuccess)
                                        Timber.w("Couldn't update book $arcId with $tagStr : ${rb2.error ?: ""}")
                                    else return@withContext true
                                }
                            } else Timber.w("Couldn't update book $arcId with $tagStr")
                        }
                    }
                } else Timber.w("Couldn't get book $arcId")
            }
        } catch (e: Exception) {
            Timber.d(e)
        }
        return@withContext false
    }
}