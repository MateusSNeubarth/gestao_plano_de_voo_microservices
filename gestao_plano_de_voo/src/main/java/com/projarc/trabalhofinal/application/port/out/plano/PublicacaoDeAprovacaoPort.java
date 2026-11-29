package com.projarc.trabalhofinal.application.port.out.plano;

import com.projarc.trabalhofinal.application.usecase.plano.evento.AprovacaoEfetivada;

import java.util.List;

public interface PublicacaoDeAprovacaoPort {
    void registrar(AprovacaoEfetivada evento);

    /** Planos aprovados sem publicação registrada (ex.: carga inicial), para a reconciliação. */
    List<Integer> planosAprovadosSemPublicacao();
}
