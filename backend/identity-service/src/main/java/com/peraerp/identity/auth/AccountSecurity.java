package com.peraerp.identity.auth;

import com.peraerp.platform.domain.AuthenticationFailedException;
import com.peraerp.platform.domain.BusinessRuleException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Service
public class AccountSecurity {
    private final JdbcTemplate db;
    private final FactorKeys keys;
    private final PasswordEncoder encoder;
    private final LoginAttemptLimiter limiter;
    private final HttpServletRequest request;
    private final boolean required;
    private final java.time.Duration maximum;

    AccountSecurity(JdbcTemplate db, FactorKeys keys, PasswordEncoder encoder, LoginAttemptLimiter limiter,
                    HttpServletRequest request, @Value("${PERA_MFA_REQUIRED:false}") boolean required,
                    @Value("${PERA_SESSION_MAX:PT12H}") java.time.Duration maximum) {
        this.maximum=maximum;
        this.db=db;
        this.keys=keys;
        this.encoder=encoder;
        this.limiter=limiter;
        this.request=request;
        this.required=required;
    }

    private void event(String action, UUID user) {
        LoggerFactory.getLogger(AccountSecurity.class).warn("PERA_SECURITY {} user={}",action,user);
    }

    void lock(UUID user, String hash) {
        if (!hash.equals(lockedHash(user))) throw denied();
    }

    private String lockedHash(UUID user) {
        return db.queryForObject("SELECT password_hash FROM app_users WHERE id=? AND active FOR UPDATE",String.class,user);
    }

    boolean enabled(UUID user) {
        return Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT FROM second_factors WHERE user_id=? AND pending_until IS NULL)",Boolean.class,user));
    }

    boolean enrollOnly(UUID user) {
        return required && !enabled(user);
    }

    UUID open(UUID user, UUID company, Instant expires) {
        String ua=Objects.toString(request.getHeader("User-Agent"),"");
        String browser=ua.contains("Edg/")?"Edge":ua.contains("Firefox/")?"Firefox":ua.contains("Chrome/")?"Chrome":
                ua.contains("Safari/")?"Safari":"Otro cliente";
        String os=ua.contains("Android")?"Android":ua.contains("Windows")?"Windows":ua.contains("iPhone")?"iPhone":
                ua.contains("iPad")?"iPad":ua.contains("Mac OS")?"macOS":ua.contains("Linux")?"Linux":"Sistema desconocido";
        UUID id=UUID.randomUUID();
        db.update("DELETE FROM login_sessions WHERE expires_at<=now()");
        db.update("INSERT INTO login_sessions(id,user_id,company_id,device,expires_at) VALUES(?,?,?,?,?)",
                id,user,company,browser+" · "+os,Timestamp.from(expires));
        return id;
    }

    /**
     * Alarga una sesión abierta sin pasar del máximo desde que se entró: llegado ahí deja de crecer y hay que volver
     * a identificarse. Devuelve la caducidad que queda, o vacío si la sesión ya no existe.
     */
    Optional<Instant> extend(UUID session, UUID user, UUID company, Instant expires) {
        return db.query("""
            UPDATE login_sessions SET expires_at=GREATEST(expires_at,LEAST(?,created_at+make_interval(secs=>?))),last_seen=now()
            WHERE id=? AND user_id=? AND company_id=? AND expires_at>now()
            RETURNING expires_at
            """,(r,n)->r.getTimestamp(1).toInstant(),Timestamp.from(expires),(double)maximum.toSeconds(),session,user,company).stream().findFirst();
    }

    public boolean valid(Jwt jwt) {
        if (jwt.getId()==null) return false;
        UUID id=UUID.fromString(jwt.getId());
        boolean ok=Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT FROM login_sessions s JOIN user_companies m USING(user_id,company_id)
            JOIN app_users u ON u.id=s.user_id JOIN companies c ON c.id=s.company_id
            WHERE s.id=? AND s.user_id=? AND s.company_id=? AND s.expires_at>now() AND u.active AND c.active AND m.active)
            """,Boolean.class,id,UUID.fromString(jwt.getSubject()),UUID.fromString(jwt.getClaimAsString("company_id"))));
        if (ok) db.update("UPDATE login_sessions SET last_seen=now() WHERE id=? AND last_seen<now()-interval '1 minute'",id);
        return ok;
    }

    record Device(UUID id,String device,String company,Instant created,Instant seen,Instant expires,boolean current) {}
    record Status(boolean enabled,boolean required,int remaining,List<Device> devices) {}

    Status status(UUID user, UUID current) {
        return new Status(enabled(user),required,db.queryForObject("SELECT count(*) FROM recovery_codes WHERE user_id=?",Integer.class,user),
            db.query("""
                SELECT s.id,s.device,c.name,s.created_at,s.last_seen,s.expires_at FROM login_sessions s
                JOIN companies c ON c.id=s.company_id WHERE s.user_id=? AND expires_at>now() ORDER BY created_at DESC
                """,(r,n)->new Device(r.getObject(1,UUID.class),r.getString(2),r.getString(3),
                    r.getTimestamp(4).toInstant(),r.getTimestamp(5).toInstant(),r.getTimestamp(6).toInstant(),
                    current.equals(r.getObject(1))),user));
    }

    void revoke(UUID user, UUID target, boolean others) {
        db.update("DELETE FROM login_sessions WHERE user_id=? AND id"+(others?"<>":"=")+"?",user,target);
    }

    private AuthenticationFailedException denied() {
        return new AuthenticationFailedException("Credenciales incorrectas o código ya utilizado.");
    }

    private String digest(String code) {
        return org.apache.commons.codec.digest.DigestUtils.sha256Hex(code.trim().toUpperCase(Locale.ROOT));
    }

    void verify(UUID user, String code, boolean consume) {
        if (code==null) throw denied();
        if (code.length()==24) {
            String hash=digest(code);
            boolean valid=consume ? db.update("DELETE FROM recovery_codes WHERE user_id=? AND digest=?",user,hash)==1 :
                    Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT FROM recovery_codes WHERE user_id=? AND digest=?)",
                            Boolean.class,user,hash));
            if (!valid) throw denied();
            if (consume) event("RECOVERY_USED",user);
            return;
        }
        var factor=db.queryForMap("SELECT encrypted,last_step FROM second_factors WHERE user_id=? AND pending_until IS NULL",user);
        long step=keys.match(user,(String)factor.get("encrypted"),code,Instant.now());
        if (step<0 || step<=(Long)factor.get("last_step")) throw denied();
        if (consume && db.update("UPDATE second_factors SET last_step=? WHERE user_id=? AND last_step<?",step,user,step)!=1)
            throw denied();
    }

    void password(UUID user, UUID current, String password, String code, String replacement) {
        String bucket="factor:"+user;
        if (limiter.isBlocked(bucket)) throw new BusinessRuleException("Espera 15 minutos antes de volver a intentarlo.");
        String hash=lockedHash(user);
        try {
            if (!com.peraerp.identity.user.PasswordPolicy.fitsBcrypt(password) || !encoder.matches(password,hash)) throw denied();
            if (!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT FROM login_sessions WHERE user_id=? AND id=? AND expires_at>now())",
                    Boolean.class,user,current))) throw denied();
            if (enabled(user)) verify(user,code,true);
            if (replacement.isBlank() || password.equals(replacement)) throw new BusinessRuleException("Elige otra contraseña.");
            com.peraerp.identity.user.PasswordPolicy.requireBcryptLength(replacement);
            db.update("UPDATE app_users SET password_hash=?,updated_at=now(),version=version+1 WHERE id=?",encoder.encode(replacement),user);
            event("PASSWORD_CHANGED",user);
        } catch (AuthenticationFailedException failed) {
            limiter.recordFailure(bucket);
            event("PASSWORD_CHANGE_FAILED",user);
            throw new BusinessRuleException("Contraseña o código incorrecto.");
        }
    }

    // Serialize enrollment, login and factor changes on the account row.
    Map<String,Object> change(UUID user, UUID current, String op, String password, String code) {
        String bucket="factor:"+user;
        if (limiter.isBlocked(bucket)) throw new BusinessRuleException("Espera 15 minutos antes de volver a intentarlo.");
        String hash=lockedHash(user);
        if (!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT FROM login_sessions WHERE user_id=? AND id=? AND expires_at>now())",
                Boolean.class,user,current))) throw denied();
        try {
            if (!com.peraerp.identity.user.PasswordPolicy.fitsBcrypt(password) || !encoder.matches(password,hash)) throw denied();
            if ("start".equals(op) && !enabled(user)) {
                String seed=keys.random(20);
                db.update("""
                    INSERT INTO second_factors(user_id,encrypted,pending_until,pending_session) VALUES(?,?,now()+interval '10 minutes',?)
                    ON CONFLICT(user_id) DO UPDATE SET encrypted=excluded.encrypted,pending_until=excluded.pending_until,
                    pending_session=excluded.pending_session WHERE second_factors.pending_until IS NOT NULL
                    """,user,keys.encrypt(user,seed),current);
                return Map.of("secret",seed);
            }
            if ("confirm".equals(op) && !enabled(user)) {
                var pending=db.queryForList("""
                    SELECT encrypted FROM second_factors WHERE user_id=? AND pending_session=? AND pending_until>now()
                    """,String.class,user,current);
                if (pending.isEmpty()) throw new BusinessRuleException("Inicia de nuevo la configuración del segundo factor.");
                long step=keys.match(user,pending.getFirst(),code,Instant.now());
                if (step<0) throw denied();
                db.update("UPDATE second_factors SET pending_until=NULL,pending_session=NULL,last_step=? WHERE user_id=?",step,user);
            } else if (enabled(user) && Set.of("disable","renew").contains(op)) {
                if (required && op.equals("disable")) throw new BusinessRuleException("El doble factor es obligatorio.");
                verify(user,code,true);
            } else throw new BusinessRuleException("Actualiza el estado de seguridad de la cuenta.");
            limiter.recordSuccess(bucket);
            revoke(user,current,true);
            event("MFA_"+op.toUpperCase(Locale.ROOT),user);
            if ("disable".equals(op)) {
                db.update("DELETE FROM second_factors WHERE user_id=?",user);
                return Map.of();
            }
            db.update("DELETE FROM recovery_codes WHERE user_id=?",user);
            List<String> codes=new ArrayList<>();
            for (int n=0;n<8;n++) {
                String recovery=keys.random(15);
                db.update("INSERT INTO recovery_codes VALUES(?,?)",user,digest(recovery));
                codes.add(recovery);
            }
            return Map.of("codes",codes);
        } catch (AuthenticationFailedException failed) {
            limiter.recordFailure(bucket);
            event("MFA_FAILED",user);
            throw new BusinessRuleException("Contraseña o código incorrecto, caducado o ya utilizado.");
        }
    }
}
