# Pruebas de Docker, migración y capacidad

## Antes de tocar la instalación de Pedro

Trabaja en una carpeta nueva. Cambiar de rama en el repositorio que usa el servidor o arrancar Compose sin indicar el proyecto puede reutilizar la instalación actual. El nombre por defecto sigue siendo pera-erp. No uses down -v ni elimines volúmenes. No subas archivos de entorno, volcados, certificados ni tokens.

Desde una consola PowerShell limpia, sin variables de producción, usa Docker Compose 2.24.4 o posterior y Node 22 o posterior. Comprueba con docker compose ls y docker volume ls que los nombres de laboratorio estén libres. Los siguientes comandos se ejecutan en la nueva copia. Cada laboratorio usa volúmenes independientes. El rendimiento se verá afectado si se ejecutan varios entornos a la vez.

```powershell
git clone --branch raul https://github.com/CODIGOAFRX/PERA.git PERA-ensayo
Set-Location PERA-ensayo
./scripts/init-deployment.ps1
$lab = @('--env-file','infra/.env','-f','infra/docker-compose.yml','-f','infra/compose.lab.yml')
$env:PERA_LAB_MFA_REQUIRED='true'
docker compose -p pera-ensayo @lab config --quiet
docker compose -p pera-ensayo @lab up -d --build --wait
docker compose -p pera-ensayo @lab ps
```

Si config o up falla, detente y revisa el servicio afectado. Comprueba que database-provisioner termina con código 0 y los servicios están sanos. Abre http://127.0.0.1:15173 y usa admin con PERA_BOOTSTRAP_ADMIN_PASSWORD del fichero nuevo. Comprueba el QR, códigos de recuperación, inicio en dos navegadores, cierre remoto y permisos. Prueba guardar un logo y un documento de envío. En Configuración revisa el certificado fiscal de pruebas sin activar remisiones. Para traslados entre entornos revisa también permisos de escritura del usuario pera en los dos volúmenes de ficheros.

## Laboratorio separado de carga

Detén solo el ensayo para liberar puertos. El siguiente proyecto usa datos ficticios. El alta automática de sesiones es exclusiva del laboratorio local sin MFA. Nunca cambies esa política en la instalación normal. No reutilices las claves del laboratorio en producción.

```powershell
docker compose -p pera-ensayo @lab stop
$env:PERA_LAB_MFA_REQUIRED='false'
docker compose -p pera-carga @lab up -d --wait
docker compose -p pera-carga @lab ps
```

Carga desde la interfaz datos ficticios representativos de clientes, catálogo y ventas. Evita las pruebas sobre una copia de datos reales. Abre otra terminal con docker stats para anotar CPU y memoria. En la primera terminal ejecuta lo siguiente.

```powershell
$env:PERA_LOAD_CONFIRM='LOCAL_TEST'
$env:PERA_LOAD_USER='admin'
$env:PERA_LOAD_PORT='18080'
$env:PERA_LOAD_USERS='400'
$env:PERA_LOAD_SECONDS='60'
$env:PERA_LOAD_PASSWORD=((Get-Content infra/.env | Where-Object { $_ -like 'PERA_BOOTSTRAP_ADMIN_PASSWORD=*' }) -split '=',2)[1]
try { node scripts/load-local.mjs } finally { Remove-Item Env:PERA_LOAD_PASSWORD }
docker compose -p pera-carga @lab stop
Remove-Item Env:PERA_LAB_MFA_REQUIRED
```

El script recibe 1, 10, 100, 200, 300 o 400 sesiones. Abre como máximo cuatro por segundo y mantiene una sesión distinta por usuario virtual con la misma cuenta. Cada sesión alterna consultas de clientes, documentos, productos y estado de sesión con pausas de 3,5 a 4,5 segundos. El calentamiento y cierre quedan fuera de la latencia. Comprueba los cuerpos JSON, detiene el aumento si los errores llegan al 1 % o el percentil 95 alcanza un segundo, y corta antes si hay al menos diez fallos y superan el 5 %. Son objetivos iniciales, no un acuerdo de servicio. Verifica que los cierres sin confirmar sean cero.

Anota hardware, versión, recursos asignados a Docker, cantidades de datos, peticiones, errores, percentiles 50/95/99, CPU, memoria y registros de los servicios. Repite con 300 segundos por tramo. Esta prueba entra por el gateway y no incluye Nginx, TLS, navegadores, escrituras, múltiples empresas ni inicios simultáneos con MFA. Antes de prometer capacidad, mide también estos escenarios en preproducción y ajusta los límites por IP para oficinas con salida compartida. Los límites actuales de 30 solicitudes de API por segundo por IP y 30 accesos por minuto pueden generar 429 aunque el servidor tenga recursos libres. No retires los límites en producción.

## Ensayar la migración existente

1. Guarda la versión desplegada y el nombre del proyecto actual. Haz y restaura una copia de las siete bases, documentos, logos y claves en un entorno aislado sin salida a AEAT, B2Brouter, correo ni otros servicios. No ejecutes el laboratorio de carga contra esta copia. Haz la primera prueba de migración sobre una réplica con el acceso externo cerrado.
2. Conserva el .env anterior protegido. En una carpeta privada con una copia de los valores efectivos ejecuta `./scripts/prepare-upgrade.ps1 -Source RUTA_DE_LA_COPIA`. Genera .env.upgrade sin sobrescribir el original. Si antes se usaban valores implícitos recupera los reales antes de continuar. Nunca sustituyas una clave de cifrado que ya protegía datos. La contraseña del alta inicial debe tener al menos 15 caracteres y como máximo 72 bytes. Cambiar esa variable no modifica la contraseña de un administrador existente.
3. Comprueba antes de migrar que existe un propietario activo con contraseña conocida y empresa activa. Revisa las variables personalizadas, las credenciales antiguas y los permisos. Usa el candidato como --env-file de la réplica con un nombre de proyecto exclusivo. El aprovisionador asigna propietarios de objetos a roles nuevos. No basta volver a una imagen antigua para revertir todos los cambios. Si hay problemas restaura la copia completa y la configuración correspondiente.
4. Actualiza todos los servicios coordinadamente. Comprueba inicio con la contraseña anterior, registro de doble factor, acceso a cada empresa y recuentos de datos. Revisa las cuentas de prueba antiguas. Los tokens previos ya no sirven. La migración V18 pausa AEAT. Si se usaba factura_e.ini importa de nuevo el P12/PFX desde Configuración, valida el NIF y el entorno y revisa los pendientes antes de reactivar.
5. Para un cliente sigue la [guía de seguridad](36-seguridad-despliegue.md) con compose.client.yml, HTTPS, alertas y almacenamiento de copias externo. El laboratorio no verifica esos servicios.

## Referencia local del 22 de diciembre de 2026

Windows, Java 21, PostgreSQL 18, Node 24, gateway local 8080, una cuenta temporal, datos de demostración, 20 segundos por tramo. Los tiempos se miden por petición. Los servicios ya estaban arrancados y fueron calentándose durante los tramos. La mejora entre tramos no implica que aumentar la carga acelere PERA.

| Sesiones | Consultas | Errores | p50 ms | p95 ms | p99 ms |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 100 | 497 | 0 | 26 | 40 | 75 |
| 200 | 993 | 0 | 18 | 30 | 72 |
| 300 | 1491 | 0 | 9 | 18 | 26 |
| 400 | 2007 | 0 | 7 | 8 | 10 |

Se confirmaron los 400 cierres y los ocho servicios respondieron al terminar. Este ensayo breve no determina el límite de capacidad de una instalación de cliente.
