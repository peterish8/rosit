package com.peterish8.rosit.data

import android.content.Context
import android.net.Uri
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A book somebody read: what it said, and what it left behind. It never appears among ordinary memories. */
@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String = "",
    val said: String = "",
    val felt: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    /** False while it is still being made. It is stored from the first word on. */
    val kept: Boolean = false,
    val trashedAt: Long? = null,
)

/** A photo of the book, or a voice. [part] is one of the names in [BookStore]. */
@Entity(tableName = "book_files", primaryKeys = ["bookId", "part", "position"],
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE)])
data class BookFileEntity(val bookId: String, val part: String, val position: Int, val relativePath: String, val mimeType: String, val byteCount: Long, val sha256: String)

/** One more thought about a book, on the day it came. A voice belongs to it when its [part] is the same. */
@Entity(tableName = "book_notes", primaryKeys = ["bookId", "part"],
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE)])
data class BookNoteEntity(val bookId: String, val part: String, val text: String, val createdAt: Long)

/** What a search model made of one text. It can always be made again, so it is not in a backup. */
@Entity(tableName = "meaning", primaryKeys = ["kind", "owner", "model"])
class MeaningEntity(val kind: String, val owner: String, val model: String, val stamp: String, val data: ByteArray)
class MeaningStamp(val owner: String, val stamp: String)

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY createdAt DESC") suspend fun books(): List<BookEntity>
    @Query("SELECT * FROM book_files ORDER BY position") suspend fun files(): List<BookFileEntity>
    @Query("SELECT * FROM book_files WHERE bookId=:id") suspend fun filesOf(id: String): List<BookFileEntity>
    @Query("SELECT * FROM book_notes ORDER BY createdAt, rowid") suspend fun notes(): List<BookNoteEntity>
    @Insert suspend fun putNotes(notes: List<BookNoteEntity>)
    @Query("DELETE FROM book_notes WHERE bookId=:id") suspend fun clearNotes(id: String)
    @Upsert suspend fun put(book: BookEntity)
    @Insert suspend fun putFiles(files: List<BookFileEntity>)
    @Query("DELETE FROM book_files WHERE bookId=:id") suspend fun clearFiles(id: String)
    @Query("DELETE FROM books WHERE id=:id") suspend fun delete(id: String)
    @Transaction suspend fun save(book: BookEntity, files: List<BookFileEntity>, notes: List<BookNoteEntity>?) { put(book); clearFiles(book.id); putFiles(files); if (notes != null) { clearNotes(book.id); putNotes(notes) } }

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMeaning(row: MeaningEntity)
    @Query("SELECT owner, stamp FROM meaning WHERE kind=:kind AND model=:model") suspend fun stamps(kind: String, model: String): List<MeaningStamp>
    @Query("SELECT * FROM meaning WHERE kind=:kind AND model=:model AND owner=:owner") suspend fun meaning(kind: String, model: String, owner: String): MeaningEntity?
    @Query("DELETE FROM meaning WHERE kind=:kind AND owner=:owner") suspend fun forget(kind: String, owner: String)
    @Query("DELETE FROM meaning WHERE model=:model") suspend fun forgetModel(model: String)
}

/** Books and their files. The files have their own folder, so tidying up memories can never touch them. */
class BookStore(private val context: Context, private val db: RositDatabase) {
    private val dao = db.bookDao()
    val media = PrivateMediaStore(context)

    suspend fun all(): List<Triple<BookEntity, List<BookFileEntity>, List<BookNoteEntity>>> = withContext(Dispatchers.IO) {
        db.withTransaction { val files = dao.files().groupBy { it.bookId }; val notes = dao.notes().groupBy { it.bookId }; dao.books().map { Triple(it, files[it.id].orEmpty(), notes[it.id].orEmpty()) } }
    }
    /** Without [notes] the thoughts already there stay as they are. */
    suspend fun save(book: BookEntity, files: List<BookFileEntity>, notes: List<BookNoteEntity>? = null) = withContext(Dispatchers.IO) {
        // What is taken out now starts its day of waiting now, however old it is, so Undo always finds it.
        dao.filesOf(book.id).filter { old -> files.none { it.relativePath == old.relativePath } }.forEach { media.file(it.relativePath).setLastModified(System.currentTimeMillis()) }
        dao.save(book, files, notes)
    }
    suspend fun delete(id: String) = withContext(Dispatchers.IO) { dao.filesOf(id).forEach { media.file(it.relativePath).setLastModified(System.currentTimeMillis()) }; dao.delete(id); dao.forget("book", id); tidy() }

    /** Copies a photo or voice into Rosit. It belongs to nobody until the book is saved with it. */
    suspend fun take(uri: Uri, mime: String?, bookId: String, part: String, position: Int): BookFileEntity {
        val item = media.stage(context.contentResolver, uri, mime)
        try {
            require(item.mimeType.startsWith(if (part == PHOTO) "image/" else "audio/")) { "Unsupported media type" }
            val file = media.promoteBook(item)
            return BookFileEntity(bookId, part, position, media.relativePath(file), item.mimeType, item.byteCount, item.sha256)
        } finally { media.discardStage(item.stagingId) }
    }

    /** Files no book needs any more go after a day, so taking one out can be undone until then. */
    suspend fun tidy() = withContext(Dispatchers.IO) { PrivateMediaStore.mediaWriteLock.withLock { media.tidyBooks(dao.files().map { it.relativePath }.toSet()) } }

    companion object { const val PHOTO = "photo"; const val SAID = "said"; const val FELT = "felt" }
}
