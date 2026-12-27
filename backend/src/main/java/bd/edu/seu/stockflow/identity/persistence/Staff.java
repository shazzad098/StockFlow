package bd.edu.seu.stockflow.identity.persistence;

import bd.edu.seu.stockflow.platform.persistence.CreatedEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="users")
public class Staff extends CreatedEntity {
    @Column(name="login_normalized") String login;
    String name;
    String email;
    String passwordHash;
    boolean enabled;
    long securityVersion;
    @Version long version;
    Long createdBy;
    Instant updatedAt;

    protected Staff() {}

    public Staff(String login, String name, String hash, Long creator, Instant now) {
        this.login=login;
        this.name=name;
        passwordHash=hash;
        createdBy=creator;
        enabled=true;
        updatedAt=now;
    }

    public boolean enabled() { return enabled; }
    public String passwordHash() { return passwordHash; }
    public long securityStamp() { return securityVersion; }
    public long version() { return version; }
    public void changeAccess(boolean active, Instant now) {
        enabled=active;
        securityVersion++;
        updatedAt=now;
    }
    public void changePassword(String hash, Instant now) {
        passwordHash=hash;
        changeAccess(enabled,now);
    }
    public void profile(String name, String email, Instant now) {
        this.name=name;
        this.email=email;
        updatedAt=now;
    }
}

