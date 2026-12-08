# Formas de pago completas (borrador de diseño, sin implementar)

Diseño a partir de cómo trabajan con formas de pago las empresas reales que usarán PERA.

## Lo que ya tiene PERA

Finance: `payment_methods` (código, nombre, activa) y `payment_schedule_rules` (plazo n, días, %). Solo alta y listado (`POST/GET /api/v1/payment-methods`), sin edición. `PaymentScheduleCalculator` suma días naturales, redondea a 4 decimales y deja la diferencia en el último plazo. El cliente guarda `defaultPaymentMethodId` (master-data). Ventas solo lee el nombre para imprimirlo.

## Lo que falta

| Qué hace falta | En PERA |
|---|---|
| Número de recibos (hasta 5) y días de cada vencimiento | Ya cubierto por las reglas (días + %). |
| Importe: el total entre el número de recibos, redondeado a 2 decimales; la diferencia de redondeo va al **primero** | Cambiar el calculador: 2 decimales y diferencia al primer plazo. |
| Remesable, aceptable, a la orden y transferencia | Columnas booleanas nuevas (finance `V8`). |
| Concepto contable (CO, RG, RP, CV, TS, RD, PA, CF…) | Columna `accounting_concept` (4). |
| Código Facturae (01 contado, 03 recibo, 04 transferencia, 05 letra aceptada, 06 crédito documentario, 08 letra pendiente de aceptar, 10 pagaré no a la orden, 12 reposición, 18 contra reembolso) | Columna `facturae_code` (lista oficial 01–19). |
| Escalado (desde, hasta, forma destino): según el total de la factura se usa otra forma de pago y se cambia en el documento | Tabla `payment_method_scales`; al generar vencimientos se elige la escala con `desde <= total <= hasta`. |
| Meses de 30 días (ajuste por empresa) | Ajuste por empresa en finance. Días múltiplo de 30 → se suman meses conservando el día (31 pasa a 30; febrero como mucho 28); no múltiplo y ≥ 30 → se suman los meses enteros y el resto más un día; menos de 30 → días naturales. |
| Días de pago del cliente (hasta 3) | Master-data `V13` (`payment_day1..3`). Tras sumar los días, se lleva al primer día de pago ≥ el día del vencimiento en ese mes (recortado al fin de mes); si no hay, al primer día de pago del mes siguiente. |
| Ajuste del vencimiento al día de pago de la empresa | Pendiente: hay que confirmar la regla antes de implementarla. |
| Vacaciones del cliente y festivos | Siguiente fase. |
| Varias formas de pago por cliente, una principal | Siguiente fase. |
| Lista de formas | Cada empresa tiene la suya: ofrecer «Cargar formas habituales» (Contado, Transferencia, Recibo 30/60/90, 30-60, 30-60-90, Pagaré 60, Confirming 60, Tarjeta, Reposición). |

## Orden de trabajo previsto

1. Finance `V8`: campos nuevos, escalas y ajuste de meses de 30 días; `PUT /api/v1/payment-methods/{id}`; formas habituales.
2. Calculador nuevo con pruebas de casos reales; `GenerateDueDatesRequest` con `customerId` opcional para leer los días de pago del cliente en master-data.
3. Master-data `V13`: días de pago en la ficha de cliente.
4. Pantallas: Finanzas (ficha completa de la forma de pago) y Clientes (días de pago).
