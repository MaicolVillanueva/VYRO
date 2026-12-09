package com.vyro.app.controller;

import com.vyro.app.service.AsistenteAiService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/asistente")
public class AsistenteAiController {

    private final AsistenteAiService asistenteService;

    public AsistenteAiController(AsistenteAiService asistenteService) {
        this.asistenteService = asistenteService;
    }

    @GetMapping
    public String verAsistente(Model model) {
        model.addAttribute("resumenInicial", asistenteService.responder("resumen"));
        return "asistente";
    }

    @PostMapping("/preguntar")
    @ResponseBody
    public AsistenteAiService.RespuestaAi preguntar(@RequestParam String pregunta) {
        return asistenteService.responder(pregunta);
    }
}