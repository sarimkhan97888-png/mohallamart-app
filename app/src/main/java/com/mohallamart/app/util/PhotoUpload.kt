package com.mohallamart.app.util

import android.content.Context
import android.net.Uri
import com.mohallamart.app.data.ApiException
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.apiCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/** Photo chuno -> chhota JPEG banao -> server par upload -> "/img/12" jaisa url wapas. */
suspend fun uploadPhoto(ctx: Context, uri: Uri): Result<String> {
    val bytes = withContext(Dispatchers.Default) { ImageUtil.compress(ctx, uri) }
        ?: return Result.failure(ApiException(-1, tr("Couldn't read that photo. Try another one.", "यह फ़ोटो पढ़ी नहीं जा सकी। कोई दूसरी फ़ोटो आज़माएँ।")))
    return apiCall { Net.api.upload(bytes.toRequestBody("image/jpeg".toMediaType())).url }
}
