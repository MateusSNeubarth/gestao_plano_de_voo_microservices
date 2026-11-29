package com.projarc.trabalhofinal.application.port.out.plano;

import com.projarc.trabalhofinal.application.usecase.plano.evento.AprovacaoEfetivada;

public interface PublicacaoDeAprovacaoPort {
    void registrar(AprovacaoEfetivada evento);
}
