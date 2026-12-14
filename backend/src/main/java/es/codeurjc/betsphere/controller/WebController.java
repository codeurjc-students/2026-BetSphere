package es.codeurjc.betsphere.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class WebController {

    @GetMapping({"/", "/matches", "/match/{id}", "/team/{id}", "/sport/{id}",
            "/competition/{id}", "/login", "/register", "/profile", "/history", "/admin",
            "/admin/imports", "/admin/statistics", "/admin/matches", "/admin/matches/{id}"})
    public String index(@PathVariable(name = "id", required = false) String id) {
        return "forward:/index.html";
    }
}
