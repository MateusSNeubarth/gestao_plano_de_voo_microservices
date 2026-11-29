package com.projarc.trabalhofinal.adapter.in.rest.controller.plano;

import com.projarc.trabalhofinal.adapter.in.rest.dto.plano.request.TrechoRequest;
import com.projarc.trabalhofinal.adapter.in.rest.dto.plano.response.PlanoDeVooResponse;
import com.projarc.trabalhofinal.adapter.in.rest.mapper.PlanoRestMapper;
import com.projarc.trabalhofinal.application.model.UsuarioAtual;
import com.projarc.trabalhofinal.application.port.in.plano.PlanoDeVooInPort;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/planos/{id}/percurso/trechos")
@RequiredArgsConstructor
public class TrechoController {

    private final PlanoDeVooInPort planoDeVoo;

    @PutMapping("/{ordem}")
    public ResponseEntity<PlanoDeVooResponse> alterarTrecho(@PathVariable Integer id, @PathVariable Integer ordem,
                                                            @RequestBody TrechoRequest request,
                                                            @RequestHeader("X-Usuario") String usuario,
                                                            @RequestHeader("X-Papel") String papel) {
        var plano = planoDeVoo.alterarTrecho(id, ordem, PlanoRestMapper.toDomain(request), new UsuarioAtual(usuario, papel));
        return ResponseEntity.ok(PlanoRestMapper.fromDomain(plano));
    }
}
