package bd.edu.seu.stockflow.platform.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaRoutes {
    @GetMapping({"/login","/dashboard","/profile","/pos","/sales","/sales/{id:[0-9]+}","/payments","/customers",
        "/suppliers","/inventory","/purchases","/products","/admin/users","/dispatch","/my-deliveries"})
    public String index(){return "forward:/index.html";}
}
