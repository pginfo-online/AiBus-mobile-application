package com.worknai.aibus.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.*
import android.util.Base64
import androidx.core.content.edit
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

@Entity data class Recent(@PrimaryKey val pair: String, val route: String, val used: Long)

@Dao
interface Routes {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(item: Recent)

    @Query("SELECT * FROM Recent ORDER BY used DESC LIMIT 4") suspend fun recent(): List<Recent>

    @Query(
        "DELETE FROM Recent WHERE pair NOT IN (SELECT pair FROM Recent ORDER BY used DESC LIMIT 4)"
    )
    suspend fun trim()
}

@Database(entities = [Recent::class], version = 1, exportSchema = false)
abstract class TravelDb : RoomDatabase() {
    abstract fun routes(): Routes
}

private val Context.preferences by
    preferencesDataStore(
        name = "appearance",
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    )

interface TravelStore {
    val theme: Flow<String>
    suspend fun setTheme(value: String)
    val routes: Routes
    fun cleanTickets(all: Boolean = false)
    fun write(name: String, value: String?)
    fun read(name: String): String?
}

@Singleton
class Storage @Inject constructor(@param:ApplicationContext private val context: Context) : TravelStore {
    override fun cleanTickets(all: Boolean) {
        val cutoff = System.currentTimeMillis() - 3600000
        java.io
            .File(context.cacheDir, "ticket-share")
            .listFiles()
            ?.filter { all || it.lastModified() < cutoff }
            ?.forEach { it.delete() }
    }

    private val mode = stringPreferencesKey("mode")
    override val theme =
        context.preferences.data.catch { emit(emptyPreferences()) }.map { it[mode] ?: "System" }

    override suspend fun setTheme(value: String) {
        context.preferences.edit { it[mode] = value }
    }

    override val routes by lazy {
        Room.databaseBuilder(context, TravelDb::class.java, "routes.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
            .routes()
    }
    private val prefs by lazy { context.getSharedPreferences("vault", Context.MODE_PRIVATE) }

    private fun getOrCreateKey(): SecretKey {
        val alias = "aibus-local-v1"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey(alias, null) as? SecretKey
            ?: KeyGenerator.getInstance(KEY_ALGORITHM_AES, "AndroidKeyStore")
                .apply {
                    init(
                        KeyGenParameterSpec.Builder(alias, PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
                            .setBlockModes(BLOCK_MODE_GCM)
                            .setEncryptionPaddings(ENCRYPTION_PADDING_NONE)
                            .build()
                    )
                }
                .generateKey()
    }

    override fun write(name: String, value: String?) {
        val critical =
            name in setOf("tokens", "checkoutHold", "pending", "guest", "guestCheckoutHold", "guestPending")
        if (value == null) {
            val edit = prefs.edit().remove(name)
            if (critical) check(edit.commit()) else edit.apply()
            return
        }
        val sealed =
            runCatching {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
                    cipher.updateAAD(name.toByteArray())
                    Base64.encodeToString(
                        cipher.iv + cipher.doFinal(value.toByteArray()),
                        Base64.NO_WRAP,
                    )
                }
                .getOrNull()
        if (critical) {
            // Critical writes need the disk commit result. KTX edit returns Unit.
            checkNotNull(sealed) { "Could not encrypt checkout state" }
            val edit = prefs.edit().putString(name, sealed)
            check(edit.commit()) { "Could not persist checkout state" }
        } else if (sealed != null) prefs.edit { putString(name, sealed) }
    }

    override fun read(name: String): String? {
        val encoded = prefs.getString(name, null) ?: return null
        return runCatching {
                val bytes = Base64.decode(encoded, Base64.NO_WRAP)
                require(bytes.size > 12)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    getOrCreateKey(),
                    GCMParameterSpec(128, bytes, 0, 12),
                )
                cipher.updateAAD(name.toByteArray())
                cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
            }
            .onFailure { prefs.edit { remove(name) } }
            .getOrNull()
    }
}
