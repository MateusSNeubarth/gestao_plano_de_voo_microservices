package com.projarc.trabalhofinal.adapter.in.rest.controller.plano;

import com.projarc.trabalhofinal.adapter.in.rest.dto.plano.response.SituacaoDoPlanoResponse;
import com.projarc.trabalhofinal.adapter.in.rest.dto.plano.response.ValidacaoResponse;
import com.projarc.trabalhofinal.adapter.in.rest.mapper.CicloDeVidaRestMapper;
import com.projarc.trabalhofinal.application.model.UsuarioAtual;
import com.projarc.trabalhofinal.application.port.in.plano.CicloDeVidaInPort;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/planos/{id}")
@RequiredArgsConstructor
public class CicloDeVidaController {

    private final CicloDeVidaInPort cicloDeVidaInPort;

    @PostMapping("/validacao")
    public ResponseEntity<ValidacaoResponse> validar(@PathVariable Integer id,
                                                     @RequestHeader("X-Usuario") String usuario,
                                                     @RequestHeader("X-Papel") String papel) {
        return ResponseEntity.ok(CicloDeVidaRestMapper.toValidacao(
                cicloDeVidaInPort.validar(id, new UsuarioAtual(usuario, papel))));
    }

    @PostMapping("/aprovacao")
    public ResponseEntity<SituacaoDoPlanoResponse> aprovar(@PathVariable Integer id,
                                                          @RequestHeader("X-Usuario") String usuario,
                                                          @RequestHeader("X-Papel") String papel) {
        return ResponseEntity.ok(CicloDeVidaRestMapper.toSituacao(
                cicloDeVidaInPort.aprovar(id, new UsuarioAtual(usuario, papel))));
    }

    @PostMapping("/abandono")
    public ResponseEntity<SituacaoDoPlanoResponse> abandonar(@PathVariable Integer id,
                                                             @RequestHeader("X-Usuario") String usuario,
                                                             @RequestHeader("X-Papel") String papel) {
        return ResponseEntity.ok(CicloDeVidaRestMapper.toSituacao(
                cicloDeVidaInPort.abandonar(id, new UsuarioAtual(usuario, papel))));
    }

    @PostMapping("/cancelamento")
    public ResponseEntity<SituacaoDoPlanoResponse> cancelar(@PathVariable Integer id,
                                                            @RequestHeader("X-Usuario") String usuario,
                                                            @RequestHeader("X-Papel") String papel) {
        return ResponseEntity.ok(CicloDeVidaRestMapper.toSituacao(
                cicloDeVidaInPort.cancelar(id, new UsuarioAtual(usuario, papel))));
    }
}
