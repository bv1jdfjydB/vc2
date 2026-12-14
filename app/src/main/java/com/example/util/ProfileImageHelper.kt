package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.service.FirebaseStorageService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Compresses user avatars into WebP and uploads them to Firebase Cloud Storage (`avatars/{uid}/...`),
 * falling back to the compressed local WebP file URI only if offline so local preview stays intact.
 */
object ProfileImageHelper {
    private const val TAG = "ProfileImageHelper"
    private const val MAX_AVATAR_DIMENSION = 512

    suspend fun saveAndOptimizeProfileImage(
        context: Context,
        sourceUri: Uri,
        userId: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            val webpFile = PostMediaHelper.compressImageToWebpFile(
                context = context,
                sourceUri = sourceUri,
                maxDimension = MAX_AVATAR_DIMENSION,
                quality = 82
            ) ?: run {
                Log.e(TAG, "Failed compressing profile image for $userId")
                return@withContext null
            }

            val uploadRes = FirebaseStorageService.uploadAvatarImage(webpFile)
            uploadRes.getOrElse {
                Uri.fromFile(webpFile).toString()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception optimizing profile image for $userId", e)
            null
        }
    }
}
