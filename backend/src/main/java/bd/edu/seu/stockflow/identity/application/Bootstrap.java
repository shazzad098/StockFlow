package bd.edu.seu.stockflow.identity.application;

import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.identity.persistence.StaffRepository;
import java.util.Set;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;

@Configuration
@Profile({"local","demo"})
class Bootstrap {
    @Bean
    ApplicationRunner provision(StaffRepository users, StaffService staff, Environment env,
            org.springframework.beans.factory.ObjectProvider<bd.edu.seu.stockflow.platform.demo.Classroom> classroom) {
        return args -> {
            String secret=env.getProperty("STOCKFLOW_BOOTSTRAP_PASSWORD");
            if (secret==null || users.count()!=0) return;
            var owner=staff.create(null,new StaffService.NewUser("owner","Shop administrator",Set.of(Role.ADMIN),secret));
            if (env.matchesProfiles("demo")) {
                for (String login: new String[]{"lead","till-a","till-b","rider-a","rider-b"}) {
                    var role=login.equals("lead")?Role.MANAGER:login.startsWith("till")?Role.CASHIER:Role.DRIVER;
                    staff.create(owner.id(),new StaffService.NewUser(login,login,Set.of(role),secret));
                }
                classroom.ifAvailable(seed->seed.seed(owner.id()));
            }
        };
    }
}

