# 40 — Cobros por partes, vencimientos y entregas a cuenta

Fecha: 24 de diciembre de 2026. Migración `V8` de finanzas.

## Qué hace

- **Pagar por partes.** Un recibo o una factura se puede cobrar en varias veces y cada vez con su forma: una parte en efectivo y otra con tarjeta. Lo que falta sigue pendiente.
- **Un pago para varios recibos.** En Cartera se marcan los recibos de un cliente, se escribe lo que entrega y se reparte del más antiguo al más reciente. El último puede quedar cobrado en parte.
- **Cambiar los vencimientos.** Mientras falte algo por cobrar se cambian fechas e importes, y se añaden o quitan plazos. Tienen que sumar lo pendiente. Lo ya cobrado no se toca.
- **Entregas a cuenta** en presupuestos, pedidos y albaranes confirmados. Al facturar, también con la facturación automática, se descuentan y solo se reparte en plazos el resto.

## Cómo se usa

En **Ventas**, la ficha del documento enseña lo cobrado y lo pendiente, con los botones **Entrega a cuenta**, **Registrar cobro** y **Cambiar vencimientos**. El mismo panel está en **Finanzas**. Al expedir una factura se generan solos sus vencimientos y recibos, según su forma de pago o, si no tiene, uno con su fecha de vencimiento. Si no se pueden generar en ese momento, la ficha ofrece **Generar vencimientos**.

Hace falta `finance:read` para verlo y `finance:write` para cobrar. Quien no tiene `finance:write` conserva **Marcar como cobrada**.

## Cómo está hecho

- La parte cobrada se separa en **su propio recibo**, ya cobrado (`partial_of_id`), y el original se queda con el resto. Así cada pago guarda fecha, forma y caja, y se puede devolver por separado. Remesas, listados y contabilidad siguen trabajando con recibos enteros.
- El vencimiento suma sus recibos cobrados: pendiente, parcialmente cobrado o cobrado.
- `customer_advances` guarda las entregas a cuenta. Al preparar la factura, cada una pasa a ser un vencimiento y un recibo ya cobrados. Se buscan en todos los documentos de los que viene la factura (`GET /api/v1/documents/{id}/origins`, en Ventas).
- Importe, cliente y estado del documento se leen de Ventas con la sesión del usuario, no de lo que mande la pantalla.
- Los plazos se calculan en céntimos y la diferencia del redondeo va al primero.

| Punto de acceso (`/api/v1/receipts`) | Uso |
|---|---|
| `GET /documents/{id}` | Cobrado, pendiente, recibos y entregas |
| `POST /documents/{id}/prepare` | Generar vencimientos y descontar entregas |
| `POST /documents/{id}/payments` | Cobro o entrega a cuenta |
| `PUT /documents/{id}/schedule` | Cambiar lo pendiente |
| `POST /collect` | Un pago para varios recibos |
| `POST /advances/{id}/refund` | Devolver una entrega sin facturar |

## Además

- **Tema automático**: claro de día y oscuro de noche, según el reloj y la zona horaria del ordenador, sin pedir la ubicación. El horario de verano y el de invierno salen solos. El botón fija uno u otro y vuelve a automático.
- La marca se escribe **PERA** en mayúsculas en el menú y en la entrada.

## Límites

1. **Un anticipo puede exigir factura propia con IVA** en el momento de cobrarlo. PERA registra el dinero, pero no expide esa factura: consúltalo con la asesoría.
2. Las devoluciones en efectivo no se anotan solas en la caja: hay que apuntar la retirada.
3. Con recibos en una remesa no se cambian los vencimientos. Primero hay que sacarlos.
4. Lo que se entregue de más no queda como saldo del cliente: no se admite un importe mayor que lo pendiente.
5. Generar vencimientos con el punto de acceso anterior (`/api/v1/due-dates/generate`) no descuenta las entregas a cuenta. Las pantallas ya no lo usan.
