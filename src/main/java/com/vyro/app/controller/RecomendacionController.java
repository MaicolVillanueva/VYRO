package com.vyro.app.controller;

import com.vyro.app.service.RecomendacionService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/recomendaciones")
public class RecomendacionController {

    private final RecomendacionService recomendacionService;

    public RecomendacionController(RecomendacionService recomendacionService) {
        this.recomendacionService = recomendacionService;
    }

    @GetMapping
    public String verRecomendaciones(Model model) {
        model.addAttribute("panel", recomendacionService.generarPanel());
        return "recomendaciones";
    }
}