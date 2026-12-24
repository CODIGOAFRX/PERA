package com.peraerp.sales.integration;

import java.io.IOException;

/** El proveedor ha contestado con un error. A diferencia de un corte de red, se sabe si el alta llegó a crearse. */
class ProviderHttpException extends IOException {
    private static final java.util.regex.Pattern DUPLICATE =
            java.util.regex.Pattern.compile("duplicad|duplicate|ya existe|already|has been taken", java.util.regex.Pattern.CASE_INSENSITIVE);
    private final int status;
    private final String detail;

    ProviderHttpException(int status, String detail) {
        super("HTTP " + status);
        this.status = status;
        this.detail = detail == null ? "" : detail.replaceAll("[\\p{Cntrl}]+", " ").strip();
    }

    int status() { return status; }

    /** Explicación del proveedor, recortada para guardarla junto al estado. */
    String detail() { return detail.length() > 300 ? detail.substring(0, 300) : detail; }

    /** Los datos no son válidos: repetir el mismo envío daría el mismo error. Un duplicado no: esa alta sí existe. */
    boolean rejected() { return (status == 400 || status == 422) && !DUPLICATE.matcher(detail).find(); }

    /** Clave, permisos, cuenta o límite de peticiones: no se ha creado nada y se puede reintentar. */
    boolean retryable() { return status == 401 || status == 403 || status == 404 || status == 429; }
}
