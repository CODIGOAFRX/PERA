# Certificado de factura electrónica por empresa

En **Configuración › Veri*Factu**, guarda los datos del obligado y el entorno. Usa Pruebas durante la configuración. También puedes gestionar el mismo certificado desde **Conexiones**.

1. Selecciona certificado personal o de representante, o sello de entidad.
2. Elige el P12/PFX con clave privada (hasta 2 MB) y escribe su contraseña.
3. Pulsa **Validar y guardar certificado**. El servidor comprueba la contraseña, la vigencia y que exista una única entrada de clave privada. Si falla, mantiene la conexión anterior. Si funciona, cifra la copia por empresa y deja los envíos en pausa.
4. Revisa titular, NIF, caducidad y destino. La comprobación local no acredita autorización de la AEAT.
5. Antes de reactivar la remisión revisa los registros pendientes, especialmente si cambiaste de entorno. La cola automática puede incluir registros anteriores. Elige la casilla de remisión y pulsa **Guardar conexión** cuando corresponda.

## Actualización desde instalaciones anteriores

La migración V18 pausa una vez las conexiones AEAT existentes para impedir que se reactive un certificado antiguo al retirar los perfiles externos. También pausa al cambiar el NIF o el entorno. Conserva los certificados cifrados. Si solo usabas el fichero antiguo, vuelve a importar tu P12/PFX desde la pantalla. PERA no lee ni borra las copias anteriores del servidor. Una vez verificada la migración, protege o retira las copias antiguas y las claves en texto claro siguiendo el procedimiento de la empresa.

La clave de cifrado del servidor debe mantenerse entre reinicios y respaldarse por separado. La identidad del productor se configura por instalación. B2Brouter conserva su configuración independiente en Conexiones.
