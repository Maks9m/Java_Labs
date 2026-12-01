package ua.kpi.comsys.polyglot.kotlin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import ua.kpi.comsys.polyglot.java.JavaProductRepository

class ProductRepositoryExtensionsTest {

    @Test
    fun `store header wraps repository location`() {
        assertEquals("<< STORE: KPI-COMSYS-MAIN >>", JavaProductRepository().storeHeader())
    }
}
