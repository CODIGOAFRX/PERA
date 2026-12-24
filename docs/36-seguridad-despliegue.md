# Seguridad de la cuenta y despliegue de PERA

## En la aplicación

Abre **Seguridad y dispositivos** en el menú, el TPV o el escáner. Introduce tu contraseña actual y pulsa **Configurar doble factor**. Escanea el QR con una aplicación TOTP, introduce sus seis cifras y confirma. El QR se genera en el navegador. La configuración pendiente caduca en diez minutos. Mantén sincronizados los relojes del servidor y el móvil.

Guarda los ocho códigos de recuperación en un gestor seguro separado del móvil. Cada código sustituye al del móvil una vez, junto con la contraseña. Si pierdes el móvil, entra con un código y renueva los de recuperación. Para cambiar el autenticador con MFA obligatorio se requiere intervención del administrador de la instalación tras verificar la identidad del titular. No se ofrece reinicio por correo. Nunca comuniques claves, QR o códigos a soporte.

La cuenta es común a todas las empresas asignadas. La lista muestra navegador y sistema declarados, empresa, inicio, última comprobación y caducidad. Varias pestañas pueden compartir una sesión. El navegador comprueba su validez cada minuto y el servidor en cada petición autenticada. El cierre se aplica a nuevas solicitudes. Una operación en curso podría completarse. Si falla la red durante el cierre, vuelve a entrar y cierra las demás sesiones. Cambiar la contraseña requiere 15 caracteres como mínimo y hasta 72 bytes UTF-8 y cierra todas las sesiones.

El script local mantiene cuentas de ejemplo y permite activar MFA individualmente. No uses certificados ni datos reales allí. Docker exige MFA al iniciar sesión y restringe los tokens de inscripción. El código usado para activar el factor queda consumido. Espera al siguiente para entrar. Cinco fallos dentro de 15 minutos bloquean temporalmente el acceso. Los contadores se comparten mediante PostgreSQL. La sesión dura una hora por defecto y se renueva sola mientras alguien trabaja: pasada la mitad de su vida, si ha habido actividad en los últimos 15 minutos. Nunca supera 12 horas desde que se entró (`PERA_SESSION_MAX`, por ejemplo `PT8H`). Las sesiones de la demo y las de activación del doble factor no se renuevan. Un ticket a medias en el TPV se conserva en ese navegador y reaparece al volver a entrar en la misma sesión de caja.

## Instalación en servidor dedicado

1. Genera `infra/.env` con `scripts/init-deployment.ps1` solo en instalaciones nuevas. Restringe los permisos del archivo. Se generan 15 valores independientes. Protege las claves de MFA, correo y certificados, licencias y JWT en un almacén externo con acceso auditado. La pérdida de la clave MFA impide validar los factores existentes.
2. Configura `CORS_ALLOWED_ORIGINS` con el origen HTTPS exacto y los datos de instalación de VeriFactu. Define rutas absolutas externas. En `PERA_TLS_DIR` deben existir `fullchain.pem` y `privkey.pem`. Renueva el certificado y recarga Nginx antes del vencimiento. `PERA_BACKUP_DIR` apunta al almacenamiento externo montado y `PERA_RESTIC_PASSWORD_FILE` a un fichero con una contraseña aleatoria independiente. Guarda una copia separada de esta última.
3. En Linux con Docker Compose 2.24.4 o superior ejecuta desde la raíz del proyecto los comandos siguientes. No publiques la configuración resuelta porque contiene secretos.

```bash
cd infra
docker compose -f docker-compose.yml -f compose.client.yml config --quiet
docker compose -f docker-compose.yml -f compose.client.yml up --build -d
docker compose -f docker-compose.yml -f compose.client.yml ps
```

4. Comprueba que solo se publica 443, el certificado es válido para el dominio y la red bloquea el acceso externo a PostgreSQL y a las API internas. Nginx limita conexiones y solicitudes por IP. Si usas un proxy, configura sus direcciones de confianza y la IP real. Contrata mitigación volumétrica en el proveedor y restringe la red de origen. El límite local no cubre saturación de la red.
5. Entrega al propietario la contraseña inicial por canal seguro, completa MFA y cámbiala. Usa cuentas individuales. El perfil cliente no debe usar la demo pública. Prueba las autorizaciones con varias empresas y comprueba la denegación tras retirar permisos.

## Actualización

Haz una copia verificada y ensaya la actualización en una réplica aislada. Conserva los secretos anteriores y añade únicamente los nuevos. No regeneres las claves existentes. Actualiza todos los servicios juntos. Los tokens antiguos dejan de funcionar. El aprovisionador asigna los objetos de la cuenta anterior en el esquema public de cada base a su rol de servicio. Usa un clúster exclusivo de PERA y revisa objetos con propietarios personalizados. El rol de copias tiene lectura global. El desarrollo local conserva su usuario de PostgreSQL. Retira cuentas de ejemplo y rota las contraseñas heredadas. Revisa [la migración fiscal](30-factura-e-ini-por-empresa.md) antes de reactivar envíos.

## Operación, avisos y restauración

Programa `bash /ruta/PERA/scripts/security-monitor.sh` cada cinco minutos en el host Docker y supervisa su código de salida. Registra caídas, fallos de copias, bloqueos y cambios de acceso. Para enviar avisos configura `PERA_ALERT_CURL_CONFIG` con la ruta de un archivo restringido de curl que contenga la URL HTTPS del receptor autorizado. Sin receptor solo escribe en stderr. Prueba la entrega y vigila la propia ejecución del monitor. Limita la retención de logs y el acceso al socket Docker.

El servicio de copias usa Restic, comprueba los datos y recorre los volcados con pg_restore. Crea un lote al iniciar y espera 24 horas entre ciclos. Usa almacenamiento externo con inmutabilidad, control de espacio y política de retención. El script no elimina copias. Comprueba el mensaje PERA_BACKUP_VERIFIED y la etiqueta del lote. Los volcados son independientes por base y se excluyen sesiones. Para consistencia entre bases coordina una ventana sin escrituras. Para recuperación a un instante concreto planifica también archivado WAL.

Cada mes restaura un lote completo en una red aislada sin salida a AEAT ni B2Brouter. Enumera las instantáneas de la etiqueta con `restic snapshots --tag ETIQUETA`, restaura cada ID en una carpeta vacía con `restic restore ID --target RUTA` y carga cada volcado en una base vacía con `pg_restore --exit-on-error --no-owner -d BASE ARCHIVO.dump` usando el rol correspondiente. Recupera logos y documentos, restaura las claves externas, revisa datos y permisos y documenta duración y resultado. Ante incidentes aísla el host, conserva registros, revoca sesiones, rota credenciales afectadas y valida la restauración antes de reconectar.

Antes de publicar encarga una auditoría independiente, revisa dependencias e imágenes y verifica HTTPS, copias, alertas, capacidad y controles del proveedor en la infraestructura final.

Referencias de operación — [OWASP MFA](https://cheatsheetseries.owasp.org/cheatsheets/Multifactor_Authentication_Cheat_Sheet.html), [Docker Compose](https://docs.docker.com/reference/compose-file/merge/), [PostgreSQL](https://www.postgresql.org/docs/current/app-pgdump.html) y [Restic](https://restic.readthedocs.io/en/stable/045_working_with_repos.html).
