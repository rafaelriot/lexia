package com.lexia.legalassistant

import com.lexia.legalassistant.data.repository.OfficialLawTextStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfficialLawTextStoreTest {

    @Test
    fun parseLawJsonExtractsArticlesAndMetadata() {
        val json = """
            {
              "lawId": "cpeum",
              "sourceUrl": "https://www.diputados.gob.mx/LeyesBiblio/pdf/CPEUM.pdf",
              "lastReformDate": "DOF 09-10-2026",
              "articles": {
                "16": "Nadie puede ser molestado en su persona, familia, domicilio, papeles o posesiones.",
                "115_bis": "Disposición especial."
              }
            }
        """.trimIndent()

        val loaded = OfficialLawTextStore.parseLawJson(json)
        assertEquals("cpeum", loaded.lawId)
        assertEquals("DOF 09-10-2026", loaded.lastReformDate)
        assertEquals(2, loaded.articles.size)
        assertEquals(
            "Nadie puede ser molestado en su persona, familia, domicilio, papeles o posesiones.",
            loaded.articles["16"]
        )
        assertEquals("Disposición especial.", loaded.articles["115_bis"])
    }

    @Test
    fun getFullTextWithoutInitReturnsNullSafely() {
        OfficialLawTextStore.clearCache()
        assertNull(OfficialLawTextStore.getFullText("cpeum", 16))
    }
}
