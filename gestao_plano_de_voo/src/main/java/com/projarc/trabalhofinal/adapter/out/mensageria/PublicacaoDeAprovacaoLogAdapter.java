package com.projarc.trabalhofinal.adapter.out.mensageria;

import com.projarc.trabalhofinal.application.port.out.plano.PublicacaoDeAprovacaoPort;
import com.projarc.trabalhofinal.application.usecase.plano.evento.AprovacaoEfetivada;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class PublicacaoDeAprovacaoLogAdapter implements PublicacaoDeAprovacaoPort {

    @Override
    public void registrar(AprovacaoEfetivada evento) {
        log.info("Aprovação efetivada: eventoId={} planoId={}", evento.eventoId(), evento.planoId());
    }
}