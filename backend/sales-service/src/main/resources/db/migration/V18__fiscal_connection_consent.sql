-- Al retirar los perfiles externos, una conexión cifrada antigua podría volver a enviar
-- con otro certificado. Conservarla, pero exigir que un administrador la reactive.
UPDATE fiscal_connections SET enabled = false WHERE provider = 'AEAT' AND enabled;

-- Cambiar el destino o el emisor exige volver a revisar la conexión antes de remitir.
CREATE FUNCTION pause_aeat_on_settings_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE fiscal_connections SET enabled = false
        WHERE company_id = NEW.company_id AND provider = 'AEAT' AND enabled;
    RETURN NEW;
END;
$$;

CREATE TRIGGER pause_aeat_on_settings_change
AFTER UPDATE OF environment, issuer_tax_id ON verifactu_settings
FOR EACH ROW WHEN (OLD.environment IS DISTINCT FROM NEW.environment OR OLD.issuer_tax_id IS DISTINCT FROM NEW.issuer_tax_id)
EXECUTE FUNCTION pause_aeat_on_settings_change();
