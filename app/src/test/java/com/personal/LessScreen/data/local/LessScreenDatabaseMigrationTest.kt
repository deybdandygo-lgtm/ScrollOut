package com.personal.LessScreen.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LessScreenDatabaseMigrationTest {

    @Test
    fun `MIGRATION_1_2 adds nullable perOpenLimitMinutes column without destructive SQL`() {
        val executedSql = mutableListOf<String>()
        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty() && args[0] is String) {
                executedSql.add(args[0] as String)
                return@newProxyInstance null
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        assertEquals(1, LessScreenDatabase.MIGRATION_1_2.startVersion)
        assertEquals(2, LessScreenDatabase.MIGRATION_1_2.endVersion)

        LessScreenDatabase.MIGRATION_1_2.migrate(fakeDb)

        assertEquals(
            listOf("ALTER TABLE restricted_apps ADD COLUMN perOpenLimitMinutes INTEGER"),
            executedSql,
        )
        assertFalse(executedSql.any { it.contains("DROP", ignoreCase = true) })
    }
}
