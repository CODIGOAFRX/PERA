# Facturación electrónica por empresa y serie

## Primera prueba

1. En **Configuración → Veri*Factu**, guarda el NIF y la razón social del emisor con entorno **Pruebas**. Deja desactivada la facturación mientras preparas la conexión.
2. Elige un proveedor en la misma pestaña. Para la primera prueba desmarca **Enviar automáticamente** y guarda las opciones. Si indicas una fecha de inicio solo se incluirán facturas con esa fecha o posterior. El cambio no genera altas de documentos anteriores.
3. En **Bancos de cobro**, guarda nombre e IBAN. Puedes marcar uno como principal. La ficha de ventas muestra solo los últimos cuatro dígitos. El PDF incluye el IBAN completo del banco elegido al emitir.
4. Guarda la credencial, comprueba la conexión y activa los envíos del proveedor. No guardes certificados ni claves en el repositorio. El servidor necesita la clave de cifrado persistente PERA_MAIL_ENCRYPTION_KEY.
5. En **Configuración → Series de documentos** edita la serie de destino. Revisa **Genera factura electrónica**. Las series existentes conservan la opción marcada por compatibilidad con la emisión directa.
6. Vuelve a **Veri*Factu**, activa la facturación electrónica y guarda. En **Ventas**, crea una factura F1 en EUR de hoy con datos de prueba admitidos por el proveedor. También puedes convertir un pedido o un albarán confirmado. Comprueba el banco antes de emitir.
7. Abre la factura emitida. Con proveedor externo pulsa **Enviar** una vez y luego **Consultar estado**. **Actualizar** solo relee PERA. Verifica el resultado en el panel del proveedor. El QR externo y el PDF se habilitan cuando el proveedor confirma la aceptación. En pruebas externas el correo solo se envía manualmente.

## Conexiones y límites

- **AEAT directa** mantiene el certificado P12/PFX importado en PERA, la cadena, el XML y el seguimiento existente. Producción solo admite esta vía en automático. No actives producción para hacer pruebas.
- **[Verifacti](https://www.verifacti.com/docs)** usa una clave de pruebas vinculada al emisor. PERA comprueba entorno y NIF antes de cada envío. Admite F1 y F2, además de rectificativas por diferencias en las operaciones compatibles.
- **[B2Brouter](https://docs.b2brouter.net/en/developers/testing/sandbox/)** requiere identificador de cuenta, clave de pruebas con prefijo test_ y acceso a [informes fiscales](https://developer.b2brouter.net/reference/create-tax-report). Desactiva la generación automática de informes en B2Brouter para evitar duplicados. Esta vía crea un informe fiscal F1 o F2. La entrega comercial de la factura al destinatario es un proceso distinto.
- **VIES** es opcional. Al activarlo se consulta el servicio real de la Comisión Europea para destinatarios identificados por NIF-IVA intracomunitario. Si la consulta falla, la emisión se detiene. La validación local del dígito de control español no acredita el alta censal.

## Operación

Se elige un único proveedor por empresa. Cambiarlo desactiva las conexiones. Los registros pendientes impiden cambiar de proveedor, emisor o entorno. Las facturas emitidas guardan proveedor, entorno, NIF y banco. Si la fecha o la serie excluyen la factura en pruebas no se genera alta. En producción con facturación activa se bloquea esa omisión.

El envío automático procesa también altas pendientes sin intentar. Tras un identificador remoto, PERA solo consulta el estado. Las incidencias transitorias previas al envío y las consultas tienen hasta diez intentos automáticos con espera progresiva. No vuelvas a emitir la factura. No hay subsanación ni conciliación automática de un alta incierta.

Según lo que conteste el proveedor al dar de alta:

- **Rechazo claro de los datos** (HTTP 400 o 422): queda «Rechazada» con el motivo y no bloquea a la empresa. Si el motivo es que la factura ya existe, queda «Alta sin confirmar».
- **Clave, permisos, cuenta o límite de peticiones** (401, 403, 404 o 429): queda en «Revisar conexión» y se puede reenviar al corregirlo. El 429 se reintenta solo.
- **Corte de red, error del servidor u otra respuesta**: queda «Alta sin confirmar» y nunca se repite sola.

«Resolver a mano», en la factura, cierra lo que PERA no puede saber, siempre después de mirarlo en el panel del proveedor y con confirmación: indicar su identificador si la factura está, permitir otro envío si no está, aceptar una registrada con errores ya revisados o descartar una prueba que no se envió. Queda en el historial con el usuario. Necesita el permiso `verifactu:write`.

La migración V19 se aplica en ventas con Flyway. InvoiceRoutingTest ejecuta pruebas transaccionales con PostgreSQL y transporte simulado cuando se proporciona PERA_TEST_DB_PASSWORD. El funcionamiento contra cuentas de cada proveedor se verifica aparte con credenciales de pruebas.

## Prueba manual de factura simplificada

En Ventas elige Factura y el tipo fiscal F2, con una serie reservada a simplificadas. La aplicación admite el supuesto general hasta 400 € IVA incluido. Revisa las [condiciones de la AEAT](https://sede.agenciatributaria.gob.es/Sede/ayuda/manuales-videos-folletos/manuales-practicos/manual-iva-2026/capitulo-10-obligac-formales-suj-registro/obligaciones-materia-facturacion/facturas-simplificadas.html) antes de usarlo. Para ensayar con 121 €, usa una línea libre de 100 € con IVA del 21 %. Verifica el aviso de pruebas, deja el envío en manual y desmarca Confirmar al guardar. Crear documento guarda el borrador y reserva la numeración.

Abre el borrador y usa Editar datos fiscales para cambiar el tipo o corregir la identificación antes de emitir. Al emitir una F2 o R5 el XML omite el destinatario. El QR de AEAT directa se genera al emitir. El registro queda pendiente hasta su remisión. Enviar ahora puede incluir otros registros del lote. Revisa la respuesta antes de escanear el QR.

Para rectificar usa Factura rectificativa, selecciona el cliente y una factura expedida en la misma moneda. Una F2 propone R5. En una rectificación por diferencias indica la variación, con una línea libre negativa para abonar. En una sustitución indica los importes corregidos completos. PERA incorpora al XML la base y cuota originales. Los proveedores externos mantienen los límites indicados arriba.

## Productor en el entorno de pruebas

En Configuración → Veri*Factu, la opción «Usar los datos del emisor como productor solo en pruebas» utiliza el nombre y NIF del emisor para el bloque SistemaInformatico de los próximos registros directos. Úsala solo para ensayar el desarrollo propio. Para retirarla, desmarca la opción y guarda. La migración V20 guarda una preferencia por empresa desactivada por defecto. Producción utiliza la identidad del despliegue. Esta opción no cambia el XML de registros anteriores ni los reenvía.
