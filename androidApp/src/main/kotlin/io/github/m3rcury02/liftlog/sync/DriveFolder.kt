package io.github.m3rcury02.liftlog.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Why a sync didn't work, for the screen to say in plain words. */
enum class SyncProblem {
    OFFLINE,

    /** Google wants the user to sign in or agree again. */
    SIGN_IN,
    DRIVE_FULL,

    /** The copy was written by a later version of the app. */
    NEWER,

    /** The copy can't be read. It's left as it is. */
    DAMAGED,

    /** This build isn't registered with Google (docs/release/google-sign-in.md). */
    NOT_SET_UP,
    NO_PLAY_SERVICES,

    /** Google's servers were busy, or something not foreseen. Trying again can help. */
    OTHER,
}

class SyncException(val problem: SyncProblem, message: String? = null) : IOException(message ?: problem.name)

/** The token has run out. A new one may work. */
class TokenExpired : IOException()

/**
 * Restbell's own hidden folder in the user's Google Drive. The `drive.appdata` permission reaches
 * nothing else there. Files are never changed, only added and deleted (see [SyncManager]).
 */
interface DriveFolder {
    /** The signed-in account's email address. */
    suspend fun account(token: String): String

    suspend fun list(token: String): List<String>

    /** Null when the file is gone: another phone has just replaced it. */
    suspend fun read(token: String, id: String): ByteArray?

    suspend fun add(token: String, content: ByteArray)

    suspend fun delete(token: String, id: String)
}

/** Google Drive's REST API, with nothing but Android's own HTTP client. */
class GoogleDriveFolder(private val base: String = "https://www.googleapis.com") : DriveFolder {
    override suspend fun account(token: String): String {
        val about = json(call("GET", "/drive/v3/about?fields=user(emailAddress)", token))
        return about["user"]?.jsonObject?.get("emailAddress")?.jsonPrimitive?.content
            ?: throw SyncException(SyncProblem.OTHER, "no address")
    }

    override suspend fun list(token: String): List<String> =
        json(call("GET", "/drive/v3/files?spaces=appDataFolder&pageSize=1000&orderBy=createdTime&fields=files(id)", token))["files"]
            ?.jsonArray?.map { it.jsonObject.getValue("id").jsonPrimitive.content }.orEmpty()

    override suspend fun read(token: String, id: String): ByteArray? = call("GET", "/drive/v3/files/$id?alt=media", token)

    override suspend fun add(token: String, content: ByteArray) {
        val head =
            "--$BOUNDARY\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n" +
                """{"name":"$FILE_NAME","parents":["appDataFolder"]}""" +
                "\r\n--$BOUNDARY\r\nContent-Type: application/gzip\r\n\r\n"
        val body = head.toByteArray() + content + "\r\n--$BOUNDARY--\r\n".toByteArray()
        call("POST", "/upload/drive/v3/files?uploadType=multipart&fields=id", token, body) ?: throw SyncException(SyncProblem.OTHER, "404")
    }

    override suspend fun delete(token: String, id: String) {
        call("DELETE", "/drive/v3/files/$id", token)
    }

    private fun json(bytes: ByteArray?): JsonObject =
        runCatching { Json.parseToJsonElement(bytes!!.decodeToString()).jsonObject }
            .getOrElse { throw SyncException(SyncProblem.OTHER, "not an answer from Drive") }

    /** The answer's body, or null for "not found". */
    private suspend fun call(method: String, path: String, token: String, body: ByteArray? = null): ByteArray? =
        withContext(Dispatchers.IO) {
            val c = URL(base + path).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = 15_000
                c.readTimeout = 60_000
                c.useCaches = false
                c.setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    c.doOutput = true
                    c.setFixedLengthStreamingMode(body.size)
                    c.setRequestProperty("Content-Type", "multipart/related; boundary=$BOUNDARY")
                    c.outputStream.use { it.write(body) }
                }
                when (val code = c.responseCode) {
                    in 200..299 -> c.inputStream.use { it.readBytes() }
                    404 -> null
                    401 -> throw TokenExpired()
                    else -> throw failure(code, c.errorStream?.use { it.readBytes().decodeToString() }.orEmpty())
                }
            } catch (e: SyncException) {
                throw e
            } catch (e: TokenExpired) {
                throw e
            } catch (e: IOException) {
                throw SyncException(SyncProblem.OFFLINE, e.message)
            } finally {
                c.disconnect()
            }
        }

    private fun failure(code: Int, answer: String): SyncException {
        val problem =
            when {
                code != 403 -> SyncProblem.OTHER
                "storageQuotaExceeded" in answer -> SyncProblem.DRIVE_FULL
                "accessNotConfigured" in answer || "SERVICE_DISABLED" in answer -> SyncProblem.NOT_SET_UP
                "insufficientPermissions" in answer || "SCOPE_INSUFFICIENT" in answer -> SyncProblem.SIGN_IN
                else -> SyncProblem.OTHER
            }
        return SyncException(problem, "Drive answered $code")
    }

    private companion object {
        const val FILE_NAME = "restbell-sync.json.gz"
        const val BOUNDARY = "restbell-3f1c9a7e52d84b06"
    }
}
