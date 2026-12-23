package org.stuvvion.commerce.app.desktop

import com.github.javakeyring.Keyring
import com.github.javakeyring.PasswordAccessException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64
import org.stuvvion.commerce.app.auth.InMemorySecureStorage
import org.stuvvion.commerce.app.auth.SecureStorage

/**
 * Sesión cifrada en disco con una clave que guarda el sistema: Llavero en macOS, Administrador de credenciales en Windows.
 * Si el sistema no ofrece almacén, la sesión vive solo en memoria y se pide iniciar sesión al reabrir; nunca se escribe sin cifrar.
 */
fun desktopSecureStorage(appId: String): SecureStorage = try {
    EncryptedFileStorage(dataDirectory(appId), systemKey(appId))
} catch (e: Exception) {
    InMemorySecureStorage()
} catch (e: LinkageError) { // falta la biblioteca nativa del almacén
    InMemorySecureStorage()
}

private fun dataDirectory(appId: String): Path {
    val home = Path.of(System.getProperty("user.home"))
    val os = System.getProperty("os.name").lowercase()
    val base = when {
        "win" in os && "darwin" !in os -> System.getenv("LOCALAPPDATA")?.let(Path::of) ?: home.resolve("AppData/Local")
        "mac" in os -> home.resolve("Library/Application Support")
        else -> home.resolve(".local/share")
    }
    return base.resolve(appId)
}

/** Clave de 256 bits propia de esta app y este usuario; se crea la primera vez. */
private fun systemKey(appId: String): ByteArray = Keyring.create().use { keyring ->
    val stored = try { keyring.getPassword(appId, "session-key") } catch (e: PasswordAccessException) { null }
    if (stored != null) Base64.Default.decode(stored)
    else ByteArray(32).also { SecureRandom().nextBytes(it); keyring.setPassword(appId, "session-key", Base64.Default.encode(it)) }
}

/** AES-256-GCM, un archivo por clave (iv + datos). Un archivo dañado o de otra clave se descarta: hay que volver a iniciar sesión. */
internal class EncryptedFileStorage(private val directory: Path, key: ByteArray) : SecureStorage {
    private val secret = SecretKeySpec(key, "AES")

    @Synchronized
    override fun get(key: String): String? {
        val file = file(key)
        if (!Files.exists(file)) return null
        return try {
            val raw = Files.readAllBytes(file)
            cipher(Cipher.DECRYPT_MODE, key, raw.copyOfRange(0, IV_SIZE)).doFinal(raw, IV_SIZE, raw.size - IV_SIZE).decodeToString()
        } catch (e: Exception) {
            remove(key)
            null
        }
    }

    @Synchronized
    override fun put(key: String, value: String) {
        val iv = ByteArray(IV_SIZE).also { SecureRandom().nextBytes(it) }
        val encrypted = iv + cipher(Cipher.ENCRYPT_MODE, key, iv).doFinal(value.encodeToByteArray())
        Files.createDirectories(directory)
        val temporary = Files.createTempFile(directory, "session", ".tmp")
        Files.write(temporary, encrypted)
        Files.move(temporary, file(key), REPLACE_EXISTING, ATOMIC_MOVE)
    }

    @Synchronized
    override fun remove(key: String) { Files.deleteIfExists(file(key)) }

    private fun file(key: String): Path = directory.resolve(key.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".bin")

    /** El nombre de la clave va autenticado: un archivo no puede hacerse pasar por otro. */
    private fun cipher(mode: Int, key: String, iv: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, secret, GCMParameterSpec(128, iv)); updateAAD(key.encodeToByteArray()) }

    private companion object { const val IV_SIZE = 12 }
}
