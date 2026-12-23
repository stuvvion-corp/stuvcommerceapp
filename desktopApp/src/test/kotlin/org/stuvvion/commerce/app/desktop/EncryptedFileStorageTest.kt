package org.stuvvion.commerce.app.desktop

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class EncryptedFileStorageTest {
    private val directory = Files.createTempDirectory("secure-storage")
    private fun storage(seed: Byte = 1) = EncryptedFileStorage(directory, ByteArray(32) { seed })

    @Test
    fun keepsTheSessionBetweenLaunchesWithoutWritingItInClear() {
        storage().put("auth.tokens", "token-secreto")
        assertEquals("token-secreto", storage().get("auth.tokens"))
        Files.list(directory).use { files -> files.forEach { assertFalse("token-secreto" in Files.readAllBytes(it).decodeToString()) } }
    }

    @Test
    fun discardsDataFromAnotherKeyOrDamagedFiles() {
        storage().put("auth.tokens", "a")
        assertNull(storage(seed = 2).get("auth.tokens"))
        assertNull(storage().get("auth.tokens"), "el archivo ilegible se borra")
        Files.write(directory.resolve("auth.tokens.bin"), byteArrayOf(1, 2, 3))
        assertNull(storage().get("auth.tokens"))
    }

    @Test
    fun signingOutRemovesTheFile() {
        storage().apply { put("auth.tokens", "a"); remove("auth.tokens") }
        assertNull(storage().get("auth.tokens"))
        Files.list(directory).use { assertEquals(0, it.count()) }
    }
}
