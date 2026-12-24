package com.peraerp.finance.receivable;

import com.peraerp.finance.config.CurrentBearerTokenProvider;
import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.platform.domain.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.UUID;

/** Consulta Ventas con la sesión del usuario: solo ve los documentos de su empresa. */
@Component
public class HttpSalesDocumentClient implements SalesDocumentClient {
    private final RestClient client;
    private final CurrentBearerTokenProvider token;

    public HttpSalesDocumentClient(RestClient.Builder builder, @Value("${pera.services.sales-url}") String salesUrl,
                                   CurrentBearerTokenProvider token) {
        this.client = builder.baseUrl(salesUrl).build();
        this.token = token;
    }

    @Override
    public SalesDocument find(UUID documentId) {
        return get("/api/v1/documents/{id}", documentId, SalesDocument.class);
    }

    @Override
    public List<UUID> origins(UUID documentId) {
        return List.of(get("/api/v1/documents/{id}/origins", documentId, UUID[].class));
    }

    private <T> T get(String path, UUID documentId, Class<T> type) {
        try {
            T body = client.get().uri(path, documentId).header("Authorization", "Bearer " + token.requireToken())
                    .retrieve().body(type);
            if (body != null) return body;
        } catch (HttpClientErrorException.NotFound missing) {
            throw new ResourceNotFoundException("Documento", documentId);
        } catch (RestClientException unavailable) {
            // Se dice abajo: sin los datos de Ventas no se puede cobrar con seguridad.
        }
        throw new BusinessRuleException("No se han podido consultar los datos del documento en Ventas. Inténtalo de nuevo.");
    }
}
