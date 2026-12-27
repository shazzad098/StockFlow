package bd.edu.seu.stockflow.identity.domain;

import java.io.Serializable;
import java.util.Set;

public record Actor(long id, String login, String name, String email, Set<Role> roles,
                    long version, long securityVersion) implements Serializable {
    public boolean manages() { return roles.contains(Role.ADMIN) || roles.contains(Role.MANAGER); }
    public boolean sells() { return manages() || roles.contains(Role.CASHIER); }

    public Set<String> capabilities() {
        var actions = new java.util.TreeSet<String>();
        actions.add("profile");
        if (roles.contains(Role.ADMIN)) actions.addAll(Set.of("users","settings"));
        if (manages()) actions.addAll(Set.of("dashboard","purchases","suppliers","dispatch","audit"));
        if (sells()) actions.addAll(Set.of("pos","products","customers","inventory","sales"));
        if (roles.contains(Role.DRIVER)) actions.add("my-deliveries");
        return Set.copyOf(actions);
    }
}
