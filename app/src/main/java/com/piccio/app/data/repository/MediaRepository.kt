package com.piccio.app.data.repository

import android.content.Context
import com.piccio.app.core.config.AppConfig
import com.piccio.app.core.crypto.MediaCrypto
import com.piccio.app.core.network.ApiClient
import com.piccio.app.core.storage.PiccioDatabase
import com.piccio.app.data.model.MediaAttachment
import com.piccio.app.data.model.PiccioJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File

class MediaRepository(
    private val context: Context,
    private val apiClient: ApiClient,
    private val db: PiccioDatabase,
) {
    private fun mediaDir(): File {
        val dir = File(context.filesDir, "piccio_media")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun encryptAndUploadBytes(
        rawBytes: ByteArray,
        mimeType: String,
        fileName: String,
        durationMs: Long? = null,
    ): MediaAttachment = withContext(Dispatchers.IO) {
        require(rawBytes.size + 16 <= AppConfig.MAX_MEDIA_UPLOAD_BYTES) {
            "File exceeds 25 MB limit."
        }
        val encrypted = MediaCrypto.encryptBytes(rawBytes)
        val respStr = apiClient.postBinary("/media/upload", encrypted.encryptedBytes)
        val obj = PiccioJson.parseToJsonElement(respStr) as JsonObject
        val mediaId = obj["media_id"]!!.jsonPrimitive.content
        val sizeBytes = obj["size_bytes"]?.jsonPrimitive?.longOrNull ?: rawBytes.size.toLong()

        val ext = fileName.substringAfterLast('.', "").let { if (it.isNotEmpty()) ".$it" else "" }
        val localFile = File(mediaDir(), "$mediaId$ext")
        localFile.writeBytes(rawBytes)

        MediaAttachment(
            mediaId = mediaId,
            aesKeyBase64 = encrypted.aesKeyBase64,
            ivBase64 = encrypted.ivBase64,
            mimeType = mimeType,
            fileName = fileName,
            sizeBytes = sizeBytes,
            durationMs = durationMs,
            localPath = localFile.absolutePath,
        )
    }

    suspend fun downloadAndDecrypt(
        messageId: String,
        attachment: MediaAttachment,
    ): File = withContext(Dispatchers.IO) {
        attachment.localPath?.let { path ->
            val existing = File(path)
            if (existing.exists()) return@withContext existing
        }

        val ext = attachment.fileName.substringAfterLast('.', "")
            .let { if (it.isNotEmpty()) ".$it" else "" }
        val target = File(mediaDir(), "${attachment.mediaId}$ext")
        if (target.exists()) {
            db.updateMessageLocalMediaPath(messageId, target.absolutePath)
            return@withContext target
        }

        val encryptedBytes = apiClient.getBytes("/media/${attachment.mediaId}")
        val decrypted = MediaCrypto.decryptBytes(
            encryptedBytes = encryptedBytes,
            aesKeyBase64 = attachment.aesKeyBase64,
            ivBase64 = attachment.ivBase64,
        )
        target.writeBytes(decrypted)
        db.updateMessageLocalMediaPath(messageId, target.absolutePath)
        target
    }
}
