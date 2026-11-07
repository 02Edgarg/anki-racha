package dev.ankiracha.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RevlogSqlTest {

    @Test fun `todos los mazos no une con cards y excluye ease 0`() {
        val sql = RevlogSql.reviews(null)
        assertFalse("JOIN" in sql)
        assertTrue("ease > 0" in sql)
        assertTrue(sql.endsWith("ORDER BY id"))
    }

    @Test fun `mazos elegidos filtran por mazo y por mazo original`() {
        val sql = RevlogSql.reviews(setOf(200L, 100L))
        assertTrue("(c.did IN (100,200) OR c.odid IN (100,200))" in sql)
        assertTrue("r.ease > 0" in sql)
        assertTrue("(c.did IN (100,200) OR c.odid IN (100,200))" in RevlogSql.count(setOf(100L, 200L)))
    }

    @Test fun `sin mazos elegidos la consulta sigue siendo valida`() {
        assertTrue("IN (NULL)" in RevlogSql.reviews(emptySet()))
    }

    @Test fun `hora de corte desde config y desde col conf`() {
        assertEquals(4, RevlogSql.parseRollover("4"))
        assertEquals(0, RevlogSql.parseRollover(" 0 "))
        assertEquals(5, RevlogSql.parseRollover("""{"collapseTime":1200,"rollover": 5,"x":1}"""))
        assertNull(RevlogSql.parseRollover(null))
        assertNull(RevlogSql.parseRollover("""{"collapseTime":1200}"""))
        assertNull(RevlogSql.parseRollover("24"))
        assertNull(RevlogSql.parseRollover("hola"))
    }
}
