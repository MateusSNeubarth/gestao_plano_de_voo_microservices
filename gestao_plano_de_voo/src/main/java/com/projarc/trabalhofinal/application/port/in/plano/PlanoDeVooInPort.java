package com.projarc.trabalhofinal.application.port.in.plano;

import com.projarc.trabalhofinal.application.model.UsuarioAtual;
import com.projarc.trabalhofinal.domain.model.plano.PlanoDeVoo;
import com.projarc.trabalhofinal.domain.model.plano.Status;
import com.projarc.trabalhofinal.domain.model.plano.Trecho;

import java.util.List;

public interface PlanoDeVooInPort {

    PlanoDeVoo criarPlano(PlanoDeVoo plano, UsuarioAtual usuarioAtual);

    PlanoDeVoo consultarPlano(Integer id, UsuarioAtual usuarioAtual);

    List<PlanoDeVoo> listarPlanosPorStatus(Status status, UsuarioAtual usuarioAtual);

    PlanoDeVoo substituirPercurso(Integer id, List<Trecho> trechos, UsuarioAtual usuarioAtual);

    PlanoDeVoo alterarTrecho(Integer id, int ordem, Trecho trecho, UsuarioAtual usuarioAtual);
}
