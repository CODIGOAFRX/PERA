package com.peraerp.sales.billing;

/** Cómo se juntan los albaranes de un cliente al facturar. */
public enum BillingGrouping {
    /** Todos en una factura. */
    CUSTOMER,
    /** Una factura por referencia (obra, proyecto, tienda...). */
    REFERENCE,
    /** Una factura por albarán. */
    DOCUMENT
}
