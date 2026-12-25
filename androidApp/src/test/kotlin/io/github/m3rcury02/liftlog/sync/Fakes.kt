package io.github.m3rcury02.liftlog.sync

import android.content.Intent

/** A Google account that says yes, unless told otherwise. */
class FakeGoogle(var next: (String?) -> Access = { Access.Granted("token-1") }) : GoogleAccess {
    val asked = mutableListOf<String?>()
    val dropped = mutableListOf<String>()

    override suspend fun request(account: String?): Access {
        asked += account
        return next(account)
    }

    override fun answer(data: Intent?): Access = Access.Cancelled

    override suspend fun drop(token: String) {
        dropped += token
    }
}

/** One account's app folder in Google Drive, shared by the phones signed in to it. */
class FakeDrive(private val email: String = "lifter@example.com") : DriveFolder {
    val files = linkedMapOf<String, ByteArray>()
    var uploads = 0
    private var ids = 0

    /** Runs before every call, to fail it or to let another phone in between. */
    var before: suspend (call: String) -> Unit = {}

    override suspend fun account(token: String): String {
        before("account")
        return email
    }

    override suspend fun list(token: String): List<String> {
        before("list")
        return files.keys.toList()
    }

    override suspend fun read(token: String, id: String): ByteArray? {
        before("read")
        return files[id]
    }

    override suspend fun add(token: String, content: ByteArray) {
        before("add")
        files["file-${++ids}"] = content
        uploads++
    }

    override suspend fun delete(token: String, id: String) {
        before("delete")
        files.remove(id)
    }

    fun doc(): SyncDoc = SyncManager.read(files.values.single())
}
