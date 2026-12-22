package no.nav.klage.dokument.config

import io.mockk.mockk
import no.nav.klage.dokument.repositories.DokumentEnhetRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties
import org.springframework.boot.servlet.filter.OrderedRequestContextFilter
import org.springframework.core.annotation.AnnotationUtils
import org.springframework.core.annotation.Order
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse

/**
 * MockMvc neither reproduces the servlet filter order (Spring Security is appended last) nor the
 * missing request scope (the test framework binds a request to the thread), so check the order directly.
 */
class SaksbehandlerFilterTest {
    private val order = AnnotationUtils.findAnnotation(SaksbehandlerFilter::class.java, Order::class.java)!!.value

    @Test
    fun `runs after RequestContextFilter, which activates the request scope`() {
        assertThat(order).isGreaterThan(OrderedRequestContextFilter().order)
    }

    @Test
    fun `runs after Spring Security, so unauthenticated requests never reach the database lookup`() {
        assertThat(order).isGreaterThan(SecurityFilterProperties.DEFAULT_FILTER_ORDER)
    }

    @Test
    fun `reads saksbehandler ident from POST body and passes the body on`() {
        val holder = CurrentSaksbehandlerHolder()
        val filter = SaksbehandlerFilter(currentSaksbehandlerHolder = holder, dokumentEnhetRepository = mockk<DokumentEnhetRepository>())
        val request =
            MockHttpServletRequest("POST", "/dokumentenheter").apply {
                contentType = "application/json"
                setContent(requestBody.toByteArray())
            }
        val chain = MockFilterChain()

        filter.doFilter(request, MockHttpServletResponse(), chain)

        assertThat(holder.navIdent).isEqualTo("Z999999")
        assertThat(String(bytes = chain.request!!.inputStream.readAllBytes(), charset = Charsets.UTF_8)).isEqualTo(requestBody)
    }

    private val requestBody =
        """
        {
          "avsenderMottakerList": [{"partId": null, "navn": "Test Person", "localPrint": false, "tvingSentralPrint": false, "adresse": null, "kanal": null}],
          "journalfoeringData": {
            "sakenGjelder": {"type": "PERSON", "partIdTypeId": null, "value": "01011012345"},
            "temaId": "1", "sakFagsakId": "fagsak-1", "sakFagsystemId": "1", "sakstypeId": null,
            "kildeReferanse": "kildeReferanse", "enhet": "4291", "behandlingstema": "behandlingstema",
            "tittel": "Tittel", "brevKode": "brevKode", "tilleggsopplysning": null, "inngaaendeKanal": "NAV_NO",
            "datoMottatt": "2024-01-02"
          },
          "dokumentreferanser": {"hoveddokument": {"mellomlagerId": "123", "name": "Tittel", "sourceReference": null}, "vedlegg": null, "journalfoerteVedlegg": null},
          "dokumentTypeId": "1",
          "journalfoerendeSaksbehandlerIdent": "Z999999",
          "trygderettenMetadata": null,
          "unknownField": "ignored"
        }
        """.trimIndent()
}
