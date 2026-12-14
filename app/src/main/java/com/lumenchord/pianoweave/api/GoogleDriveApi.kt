package com.lumenchord.pianoweave.api

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

data class DriveFileItem(
    val id: String?,
    val name: String?,
    val size: String?,
    val modifiedTime: String?,
    val createdTime: String? = null,
    val description: String?,
    /** Our own properties, hidden from other apps; the digest of the song's sidecars (cloud/SongSidecars). */
    val appProperties: Map<String, String>? = null
)

data class DriveFileListResponse(
    val files: List<DriveFileItem>?,
    /** Set while more files follow; passed back as pageToken to get them. */
    val nextPageToken: String? = null
)

interface GoogleDriveApi {

    @GET("drive/v3/files")
    suspend fun listFiles(
        @Header("Authorization") authHeader: String?,
        @Query("spaces") spaces: String = "appDataFolder",
        @Query("q") q: String = "'appDataFolder' in parents and trashed = false",
        @Query("fields") fields: String = "nextPageToken,files(id,name,size,modifiedTime,createdTime,description,appProperties)",
        @Query("pageSize") pageSize: Int = 1000,
        @Query("pageToken") pageToken: String? = null
    ): DriveFileListResponse

    @POST("upload/drive/v3/files")
    suspend fun uploadFile(
        @Header("Authorization") authHeader: String?,
        @Query("uploadType") uploadType: String = "multipart",
        @Body body: RequestBody
    ): DriveFileItem

    /** Updates file metadata only (e.g. the description that carries the song's metadata). */
    @PATCH("drive/v3/files/{fileId}")
    suspend fun updateFileMetadata(
        @Path("fileId") fileId: String,
        @Header("Authorization") authHeader: String?,
        @Body metadata: Map<String, String>
    ): DriveFileItem

    /** Replaces a file's content, keeping its id and metadata. */
    @PATCH("upload/drive/v3/files/{fileId}")
    suspend fun updateFileContent(
        @Path("fileId") fileId: String,
        @Header("Authorization") authHeader: String?,
        @Body body: RequestBody,
        @Query("uploadType") uploadType: String = "media"
    ): DriveFileItem

    /** Replaces a file's content and the metadata in the body's first part (multipart), in one request: never one without the other. */
    @PATCH("upload/drive/v3/files/{fileId}")
    suspend fun updateFile(
        @Path("fileId") fileId: String,
        @Header("Authorization") authHeader: String?,
        @Body body: RequestBody,
        @Query("uploadType") uploadType: String = "multipart"
    ): DriveFileItem

    @Streaming
    @GET("drive/v3/files/{fileId}")
    suspend fun downloadFile(
        @Path("fileId") fileId: String,
        @Header("Authorization") authHeader: String?,
        @Query("alt") alt: String = "media"
    ): ResponseBody

    @DELETE("drive/v3/files/{fileId}")
    suspend fun deleteFile(
        @Path("fileId") fileId: String,
        @Header("Authorization") authHeader: String?
    ): Response<ResponseBody>
}
