CREATE TABLE login_sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    company_id UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    device VARCHAR(180) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX sessions_user ON login_sessions(user_id);
CREATE INDEX sessions_expiry ON login_sessions(expires_at);

CREATE TABLE second_factors (
    user_id UUID PRIMARY KEY REFERENCES app_users(id) ON DELETE CASCADE,
    encrypted TEXT NOT NULL,
    pending_until TIMESTAMPTZ,
    pending_session UUID,
    last_step BIGINT NOT NULL DEFAULT -1
);
CREATE TABLE recovery_codes (
    user_id UUID NOT NULL REFERENCES second_factors(user_id) ON DELETE CASCADE,
    digest TEXT NOT NULL,
    PRIMARY KEY (user_id,digest)
);

CREATE FUNCTION invalidate_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME='app_users' THEN
        DELETE FROM login_sessions WHERE user_id=OLD.id;
        DELETE FROM second_factors WHERE user_id=OLD.id AND pending_until IS NOT NULL;
    ELSIF TG_TABLE_NAME='companies' THEN
        DELETE FROM login_sessions WHERE company_id=OLD.id;
    ELSIF TG_TABLE_NAME='user_companies' THEN
        DELETE FROM login_sessions WHERE user_id=OLD.user_id AND company_id=OLD.company_id;
    ELSIF TG_TABLE_NAME='user_company_roles' THEN
        DELETE FROM login_sessions s USING user_companies m
          WHERE m.id=COALESCE(OLD.user_company_id,NEW.user_company_id)
            AND s.user_id=m.user_id AND s.company_id=m.company_id;
    ELSE
        DELETE FROM login_sessions s USING roles r
          WHERE r.id=COALESCE(OLD.role_id,NEW.role_id) AND s.company_id=r.company_id;
    END IF;
    RETURN NULL;
END $$;
CREATE TRIGGER revoke_account AFTER UPDATE ON app_users FOR EACH ROW
WHEN (OLD.password_hash IS DISTINCT FROM NEW.password_hash OR OLD.active IS DISTINCT FROM NEW.active)
EXECUTE FUNCTION invalidate_sessions();
CREATE TRIGGER revoke_company AFTER UPDATE ON companies FOR EACH ROW
WHEN (OLD.active IS DISTINCT FROM NEW.active) EXECUTE FUNCTION invalidate_sessions();
CREATE TRIGGER revoke_membership AFTER UPDATE OR DELETE ON user_companies FOR EACH ROW EXECUTE FUNCTION invalidate_sessions();
CREATE TRIGGER revoke_roles AFTER INSERT OR UPDATE OR DELETE ON user_company_roles FOR EACH ROW EXECUTE FUNCTION invalidate_sessions();
CREATE TRIGGER revoke_permissions AFTER INSERT OR UPDATE OR DELETE ON role_permissions FOR EACH ROW EXECUTE FUNCTION invalidate_sessions();
