package com.peterish8.rosit.v2

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.peterish8.rosit.data.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

class LastLightTest {
    @Test fun lightFollowsTheHour() {
        assertEquals(1f,lightAt(23f,500f,52f).night)
        assertEquals(0f,lightAt(8f,500f,52f).night)
        assertEquals(1f,lightAt(12.4f,500f,52f).noon)
        assertTrue(lightAt(17.5f,500f,52f).glow>0f)
        for(h in listOf(6f,9f,12.4f,18f,21.5f,2f)) assertEquals(h,slideToHour(hourToSlide(h)),.01f)
    }
    @Test fun callTomorrow() {
        val now=LocalDateTime.parse("2026-12-22T22:29:00")
        assertEquals(now.plusDays(1).withHour(21).withMinute(30),nextCall(now,1290,1350,false){0})
        assertEquals(Again(1460),understand("call me in thirty minutes",1430))
        assertNull(understand("We walked for thirty minutes",1430))
    }
    @Test fun localLetterKeepsTamil() {
        assertTrue(plainLetter("இன்று ஒரு நல்ல நாள்",0).body.contains("இன்று ஒரு நல்ல நாள்"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class UpgradeTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()


    @Test fun oldLibraryAndSafetyCopy() {
        val ctx=instrumentation.targetContext
        val name=RositData.DATABASE_NAME
        ctx.openOrCreateDatabase(name,0,null).apply {
            val schema=java.io.File("schemas/com.peterish8.rosit.data.RositDatabase/7.json").readText()
            val entities=org.json.JSONObject(schema).getJSONObject("database").getJSONArray("entities")
            repeat(entities.length()) { i ->
                val entity=entities.getJSONObject(i)
                fun sql(item:org.json.JSONObject) = execSQL(item.getString("createSql").replace("\${TABLE_NAME}",entity.getString("tableName")))
                sql(entity)
                entity.optJSONArray("indices")?.let { indices -> repeat(indices.length()) { sql(indices.getJSONObject(it)) } }
            }
            version=7
            execSQL("INSERT INTO memories(id,clientSaveId,title,eventDate,createdAt,updatedAt,favorite) VALUES('m','s','Sunset',100,100,100,1)")
            execSQL("INSERT INTO assets VALUES('photo','hash','image/jpeg',3,'photos/test.jpg',100)")
            execSQL("INSERT INTO memory_assets VALUES('m','photo',0)")
            execSQL("INSERT INTO buckets VALUES('b','Sea',0,NULL,1,100,100)")
            execSQL("INSERT INTO memory_buckets VALUES('m','b')")
            execSQL("INSERT INTO drafts(id,clientSaveId,title,eventDate,favorite,updatedAt) VALUES('d','sd','Unfinished',100,0,100)")
            execSQL("INSERT INTO settings VALUES('sample','preserved')")
            close()
        }
        PreUpgradeCopy.make(ctx)
        val copy=java.io.File(PreUpgradeCopy.folder(ctx),name)
        assertTrue(copy.isFile)
        val room=androidx.room.Room.databaseBuilder(ctx,RositDatabase::class.java,name).allowMainThreadQueries().addMigrations(RositDatabase.MIGRATION_7_8).build()
        room.openHelper.writableDatabase.use { db ->
            fun read(q:String)=db.query(q).use { assertTrue(it.moveToFirst());it.getString(0) }
            assertEquals("Sunset",read("SELECT title FROM memories JOIN memory_assets ON id=memoryId WHERE assetId='photo'"))
            assertEquals("Sea",read("SELECT name FROM buckets JOIN memory_buckets ON id=bucketId WHERE memoryId='m'"))
            assertEquals("Unfinished",read("SELECT title FROM drafts"))
            assertEquals("preserved",read("SELECT value FROM settings"))
            assertEquals("0",read("SELECT count(*) FROM jobs"))
        }
        android.database.sqlite.SQLiteDatabase.openDatabase(copy.path,null,0).use { assertEquals(7,it.version) }
    }
}

