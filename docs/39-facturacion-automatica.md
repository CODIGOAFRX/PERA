# Facturación automática

Ventas › **Facturación automática** (`/facturacion`): factura de una vez los albaranes pendientes, según el calendario y la agrupación de cada cliente. Vale para cualquier sector.

## Cómo se usa

1. **Calendarios:** días de la semana o días del mes, no los dos. El 31 vale como fin de mes: en los meses más cortos factura el último día.
2. **Clientes:** a cada cliente, su calendario y su agrupación. Sin configurar: sin calendario y una factura por albarán, como hasta ahora.
3. **Facturar:** salen marcados los calendarios con albaranes que ya tocaba facturar. «Preparar facturas» enseña la propuesta; se revisa, se desmarca lo que no se quiera y se expide.

PERA propone y una persona expide: no hay expedición desatendida, porque una factura no se puede deshacer.

## Reglas

- **Toca facturar** lo entregado hasta el último día de facturación ya cerrado (ayer o antes). Si nadie entra ese día, no se pierde: sigue saliendo. «Albaranes hasta» permite elegir otra fecha, también hoy.
- **Agrupación:** todo en una factura, una por referencia o una por albarán. Se puede forzar una distinta en una pasada.
- **Referencia:** texto libre del albarán (obra, proyecto, tienda, vehículo…). Se hereda al convertir, no distingue mayúsculas y se corrige en el detalle hasta que se factura.
- **Siempre van en facturas distintas** los albaranes con distinto cliente, NIF, moneda o cambio, forma de pago, comercial, serie de destino o mes natural. El mes, porque la factura recapitulativa solo admite operaciones del mismo mes (art. 13 del RD 1619/2012). También por fecha si la serie copia la fecha del albarán, y por albarán si copia su número.
- **Avisos:** importe cero, cliente sin NIF (ni en el albarán ni en su ficha) y serie que ya tiene facturas simplificadas ese año salen desmarcadas; fuera de plazo es informativo (a una empresa, antes del día 16 del mes siguiente).
- **Base mínima por cliente:** oculta los clientes cuya suma no llega.
- Vencimiento: el último de los albaranes, nunca anterior a la factura.
- Cada factura va en su transacción: si una falla, las demás siguen y se dice cuál y por qué. Si dos usuarios facturan lo mismo a la vez, solo sale una.
- La factura indica de qué albarán viene cada línea, en pantalla y en el PDF. El almacén no vuelve a descontar la mercancía. Veri*Factu y el proveedor electrónico la tratan como cualquier otra.

## Técnica

Ventas, migración `V21`: `billing_calendars`, `customer_billing_rules`, `billing_reference` y `converted_to_id` en documentos (rellena los ya convertidos) y `source_label` en líneas. API `/api/v1/billing` con los permisos `documents:read` y `documents:write`.

## Límites

- Solo albaranes confirmados; los pedidos se siguen facturando de uno en uno.
- La configuración del cliente está en esta pantalla, no en su ficha.
- No envía las facturas por correo al expedirlas.
- La fecha de operación no se informa aparte en el registro Veri*Factu cuando es distinta de la de la factura, igual que en el resto de facturas. Revisarlo con el asesor antes de usarlo en producción.
