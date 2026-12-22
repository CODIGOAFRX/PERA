CREATE TABLE auth_attempts (
    bucket TEXT PRIMARY KEY,
    failures INT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX auth_attempts_expiry ON auth_attempts(expires_at);

CREATE FUNCTION log_admin_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE WARNING 'PERA_SECURITY ADMIN_CHANGE % %', TG_TABLE_NAME, TG_OP;
    RETURN NULL;
END $$;
CREATE TRIGGER monitor_accounts AFTER INSERT OR UPDATE OR DELETE ON app_users FOR EACH ROW EXECUTE FUNCTION log_admin_change();
CREATE TRIGGER monitor_roles AFTER INSERT OR UPDATE OR DELETE ON user_company_roles FOR EACH ROW EXECUTE FUNCTION log_admin_change();
CREATE TRIGGER monitor_permissions AFTER INSERT OR UPDATE OR DELETE ON role_permissions FOR EACH ROW EXECUTE FUNCTION log_admin_change();
CREATE TRIGGER monitor_access AFTER UPDATE OR DELETE ON user_companies FOR EACH ROW EXECUTE FUNCTION log_admin_change();
