package com.vigil.reader.net

import android.content.Context
import android.util.JsonReader
import com.vigil.reader.data.KevEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.InputStreamReader

/** CISA Known Exploited Vulnerabilities catalog, streamed (≈1.5 MB) with conditional GET. */
class KevClient(private val context: Context) {
    data class Result(val entries: List<KevEntry>?, val etag: String?)

    suspend fun fetch(etag: String?): Result = withContext(Dispatchers.IO) {
        val rb = Request.Builder().url(URL)
        if (!etag.isNullOrEmpty()) rb.header("If-None-Match", etag)
        Http.client(context).newCall(rb.build()).execute().use { r ->
            if (r.code == 304 || !r.isSuccessful) return@withContext Result(null, etag)
            val out = ArrayList<KevEntry>(1500)
            JsonReader(InputStreamReader(r.body!!.byteStream(), Charsets.UTF_8)).use { jr ->
                jr.beginObject()
                while (jr.hasNext()) {
                    if (jr.nextName() == "vulnerabilities") {
                        jr.beginArray()
                        while (jr.hasNext()) {
                            var id = ""; var vendor = ""; var product = ""; var name = ""; var date = ""
                            jr.beginObject()
                            while (jr.hasNext()) {
                                when (jr.nextName()) {
                                    "cveID" -> id = jr.nextString()
                                    "vendorProject" -> vendor = jr.nextString()
                                    "product" -> product = jr.nextString()
                                    "vulnerabilityName" -> name = jr.nextString()
                                    "dateAdded" -> date = jr.nextString()
                                    else -> jr.skipValue()
                                }
                            }
                            jr.endObject()
                            if (id.isNotEmpty()) out += KevEntry(id.uppercase(), vendor, product, name, date)
                        }
                        jr.endArray()
                    } else jr.skipValue()
                }
                jr.endObject()
            }
            Result(out, r.header("ETag"))
        }
    }

    companion object {
        const val URL = "https://www.cisa.gov/sites/default/files/feeds/known_exploited_vulnerabilities.json"
    }
}
