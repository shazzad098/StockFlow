package bd.edu.seu.stockflow.identity.application;

import bd.edu.seu.stockflow.identity.domain.*;
import bd.edu.seu.stockflow.identity.persistence.*;
import bd.edu.seu.stockflow.platform.web.*;
import bd.edu.seu.stockflow.platform.web.PageResponse.Window;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffService {
    public record Login(@NotBlank @Size(max=100) String login,@NotBlank @Size(max=100) String password) {}
    public record NewUser(@NotBlank @Pattern(regexp="[a-zA-Z0-9._@+ -]{1,100}") String login,
        @NotBlank @Size(max=100) String name,@NotEmpty Set<@NotNull Role> roles,@NotBlank String initialPassword) {}
    public record Access(@NotNull Long version,@NotNull Boolean enabled,@NotEmpty Set<@NotNull Role> roles) {}
    public record Profile(@NotNull Long version,@NotBlank @Size(max=100) String name,@Email @Size(max=254) String email) {}
    public record Password(@NotBlank String currentPassword,@NotBlank String newPassword) {}
    public record View(long id,String login,String name,String email,Set<Role> roles,boolean enabled,
                       long version,Set<String> capabilities) {}
    public record Event(long id,Long userId,String outcome,Instant occurredAt) {}

    private final StaffRepository repo;
    private final JdbcTemplate sql;
    private final Clock clock;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final String dummy = encoder.encode(UUID.randomUUID().toString());

    public StaffService(StaffRepository repo, JdbcTemplate sql, Clock clock) {
        this.repo=repo;
        this.sql=sql;
        this.clock=clock;
    }

    private static final String SELECT = """
        select u.*,array(select r.code from user_roles m join roles r on r.id=m.role_id
            where m.user_id=u.id order by r.code) memberships from users u
        """;

    private Actor actor(ResultSet row) throws SQLException {
        var roles=EnumSet.noneOf(Role.class);
        for (var code : (String[]) row.getArray("memberships").getArray()) roles.add(Role.valueOf(code));
        return new Actor(row.getLong("id"),row.getString("login_normalized"),row.getString("name"),
                row.getString("email"),Set.copyOf(roles),row.getLong("version"),row.getLong("security_version"));
    }

    public View view(Actor actor) { return view(actor,true); }

    private View view(Actor a, boolean enabled) {
        return new View(a.id(),a.login(),a.name(),a.email(),a.roles(),enabled,a.version(),
                enabled ? a.capabilities() : Set.of());
    }

    private View find(long id) {
        return sql.queryForObject(SELECT+" where u.id=?", (row,i)->view(actor(row),row.getBoolean("enabled")),id);
    }

    public Optional<Actor> current(long id,long stamp) {
        return sql.query(SELECT+" where u.id=? and enabled and security_version=?",
                (row,i)->actor(row),id,stamp).stream().findFirst();
    }

    public void event(Long id,String outcome) {
        sql.update("insert into login_events(user_id,outcome) values(?,?)",id,outcome);
    }

    private String normalized(String login) { return login.strip().toLowerCase(Locale.ROOT); }

    private boolean matches(String input,String hash) {
        return input.getBytes(StandardCharsets.UTF_8).length<=72 && encoder.matches(input,hash);
    }

    public Actor login(Login body) {
        var user=repo.findByLogin(normalized(body.login()));
        boolean valid=matches(body.password(),user.map(Staff::passwordHash).orElse(dummy));
        var actor=user.filter(s->valid && s.enabled()).flatMap(s->current(s.id(),s.securityStamp()));
        event(user.map(Staff::id).orElse(null),actor.isEmpty()?"FAILURE":"SUCCESS");
        return actor.orElseThrow(()->new Rejection(401,"LOGIN_FAILED","Sign-in failed."));
    }

    private String hash(String password) {
        if (password.length()<8 || password.getBytes(StandardCharsets.UTF_8).length>72 || password.isBlank())
            throw new Rejection(422,"VALIDATION_FAILED","Use at least 8 characters and at most 72 UTF-8 bytes.");
        return encoder.encode(password);
    }

    private void memberships(long id, Set<Role> roles, Long by) {
        sql.update("delete from user_roles where user_id=?",id);
        for (var role:roles)
            sql.update("insert into user_roles(user_id,role_id,created_by) select ?,id,? from roles where code=?",
                    id,by,role.name());
    }

    @Transactional
    public View create(Long by,NewUser body) {
        var login=normalized(body.login());
        if (!login.matches("[a-z0-9._@+-]{1,100}")) throw Rejection.invalid();
        if (repo.findByLogin(login).isPresent()) throw new Rejection(409,"DUPLICATE_LOGIN","Login already in use.");
        var user=repo.saveAndFlush(new Staff(login,body.name().strip(),hash(body.initialPassword()),by,clock.instant()));
        memberships(user.id(),body.roles(),by);
        return find(user.id());
    }

    private Staff lock(long id,long version) {
        var staff=repo.lock(id).orElseThrow(Rejection::missing);
        if (version!=staff.version()) throw Rejection.stale(staff.version());
        return staff;
    }

    @Transactional
    public View changeAccess(Actor by,long id,Access request) {
        if (by.id()==id && (!request.enabled() || !request.roles().contains(Role.ADMIN)))
            throw new Rejection(409,"INVALID_TRANSITION","Ask another administrator to change your own access.");
        var staff=lock(id,request.version());
        staff.changeAccess(request.enabled(),clock.instant());
        memberships(id,request.roles(),by.id());
        repo.flush();
        return find(id);
    }

    @Transactional
    public View profile(Actor actor,Profile request) {
        var user=lock(actor.id(),request.version());
        user.profile(request.name().strip(),request.email(),clock.instant());
        repo.flush();
        return find(user.id());
    }

    @Transactional
    public void password(Actor actor,Password request) {
        var user=lock(actor.id(),actor.version());
        if (!matches(request.currentPassword(),user.passwordHash())) throw Rejection.forbidden();
        user.changePassword(hash(request.newPassword()),clock.instant());
    }

    public PageResponse<View> users(Window page,Role role,Boolean enabled,String query) {
        String filter=" where true";
        var params=new ArrayList<Object>();
        if (role!=null) {
            filter+=" and exists(select 1 from user_roles m join roles r on m.role_id=r.id where m.user_id=u.id and r.code=?)";
            params.add(role.name());
        }
        if (enabled!=null) { filter+=" and u.enabled=?"; params.add(enabled); }
        if (query!=null) {
            filter+=" and position(lower(?) in lower(u.name||' '||u.login_normalized))>0";
            params.add(query.strip());
        }
        long total=sql.queryForObject("select count(*) from users u"+filter,Long.class,params.toArray());
        params.add(page.size());
        params.add(page.offset());
        return page.of(sql.query(SELECT+filter+" order by u.id limit ? offset ?",
                (row,i)->view(actor(row),row.getBoolean("enabled")),params.toArray()),total);
    }

    public PageResponse<Event> events(Window page,Long id,LocalDate from,LocalDate to) {
        if (from!=null && to!=null && from.isAfter(to)) throw Window.invalidFilter();
        String filter=" from login_events where true";
        var params=new ArrayList<Object>();
        if (id!=null) {filter+=" and user_id=?";params.add(id);}
        if (from!=null) {filter+=" and occurred_at>=?";params.add(from.atStartOfDay(clock.getZone()).toOffsetDateTime());}
        if (to!=null) {filter+=" and occurred_at<?";params.add(to.plusDays(1).atStartOfDay(clock.getZone()).toOffsetDateTime());}
        long total=sql.queryForObject("select count(*)"+filter,Long.class,params.toArray());
        params.add(page.size());
        params.add(page.offset());
        return page.of(sql.query("select *"+filter+" order by id desc limit ? offset ?",
            (row,i)->new Event(row.getLong("id"),row.getObject("user_id",Long.class),
                row.getString("outcome"),row.getTimestamp("occurred_at").toInstant()),params.toArray()),total);
    }
}
