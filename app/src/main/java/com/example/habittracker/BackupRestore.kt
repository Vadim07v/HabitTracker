package com.example.habittracker

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Резервное копирование всех данных приложения (база данных + фото из дневника) в один
// zip-файл, который можно сохранить в облако, отправить себе на почту и т.п., а потом
// восстановить на этом же или другом устройстве.

private const val BACKUP_DB_ENTRY = "habit_database"
private const val BACKUP_PHOTOS_PREFIX = "journal_photos/"

// Собирает zip со снимком базы данных и всеми фото дневника в cacheDir/backup
fun createBackupZip(context: Context): File {
    // сбрасываем WAL в основной файл базы, чтобы в бэкап попали все последние изменения
    val db = AppDatabase.getInstance(context)
    db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }

    val dbFile = context.getDatabasePath("habit_database")
    val photosDir = File(context.filesDir, "journal_photos")

    val backupDir = File(context.cacheDir, "backup").apply { mkdirs() }
    // старые zip-файлы в этой папке больше не нужны
    backupDir.listFiles()?.forEach { it.delete() }

    val timestamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.getDefault()).format(Date())
    val zipFile = File(backupDir, "ritual_backup_$timestamp.zip")

    ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
        if (dbFile.exists()) {
            zos.putNextEntry(ZipEntry(BACKUP_DB_ENTRY))
            FileInputStream(dbFile).use { it.copyTo(zos) }
            zos.closeEntry()
        }
        if (photosDir.exists()) {
            photosDir.listFiles()?.forEach { photo ->
                zos.putNextEntry(ZipEntry("$BACKUP_PHOTOS_PREFIX${photo.name}"))
                FileInputStream(photo).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }
    return zipFile
}

// Открывает системное окно "Поделиться" для готового zip-файла резервной копии
fun shareBackup(context: Context, zipFile: File) {
    val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zipFile)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Резервная копия Daily")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Сохранить резервную копию"))
}

// Восстанавливает данные из выбранного zip-файла резервной копии (полностью заменяет текущие
// привычки, записи и фото). Возвращает true при успехе. После восстановления приложение нужно
// полностью закрыть и открыть заново.
fun restoreBackupZip(context: Context, uri: Uri): Boolean {
    val stagingRoot = File(context.filesDir, ".restore-stage-${System.currentTimeMillis()}")
    return try {
        if (!stagingRoot.mkdirs()) return false
        val stagedDb = File(stagingRoot, BACKUP_DB_ENTRY)
        val stagedPhotos = File(stagingRoot, "journal_photos").apply { mkdirs() }
        var foundDb = false

        // Сначала полностью распаковываем и проверяем архив во временную папку.
        // До завершения проверки текущая база и фотографии не затрагиваются.
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    when {
                        entry.name == BACKUP_DB_ENTRY && !entry.isDirectory -> {
                            if (foundDb) return false
                            FileOutputStream(stagedDb).use { out -> zis.copyTo(out) }
                            foundDb = true
                        }
                        entry.name.startsWith(BACKUP_PHOTOS_PREFIX) && !entry.isDirectory -> {
                            val fileName = entry.name.removePrefix(BACKUP_PHOTOS_PREFIX)
                            if (fileName.isBlank() || fileName == "." || fileName == ".." ||
                                fileName.contains('/') || fileName.contains('\\')) return false
                            FileOutputStream(File(stagedPhotos, fileName)).use { out -> zis.copyTo(out) }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: return false

        if (!foundDb || !stagedDb.isFile || stagedDb.length() < 16L) return false
        val isSqliteDatabase = FileInputStream(stagedDb).use { input ->
            val signature = ByteArray(16)
            input.read(signature) == signature.size &&
                String(signature, Charsets.US_ASCII) == "SQLite format 3\u0000"
        }
        if (!isSqliteDatabase) return false

        // Только после проверки закрываем базу и подготавливаем замену.
        AppDatabase.closeInstance()
        val dbFile = context.getDatabasePath("habit_database")
        val photosDir = File(context.filesDir, "journal_photos")
        val previousDb = File(stagingRoot, "previous_database")
        val previousPhotos = File(stagingRoot, "previous_photos")
        val hadDatabase = dbFile.exists()
        if (hadDatabase) dbFile.copyTo(previousDb, overwrite = true)

        if (photosDir.exists() && !photosDir.renameTo(previousPhotos)) return false
        try {
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            dbFile.parentFile?.mkdirs()
            stagedDb.copyTo(dbFile, overwrite = true)

            if (!stagedPhotos.renameTo(photosDir)) {
                throw IllegalStateException("Не удалось заменить фотографии")
            }
        } catch (e: Exception) {
            dbFile.delete()
            if (hadDatabase && previousDb.exists()) previousDb.copyTo(dbFile, overwrite = true)
            photosDir.deleteRecursively()
            if (previousPhotos.exists()) previousPhotos.renameTo(photosDir)
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            throw e
        }

        true
    } catch (e: Exception) {
        false
    } finally {
        stagingRoot.deleteRecursively()
    }
}

