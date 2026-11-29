package com.projarc.trabalhofinal.application.port.in.plano;

import com.projarc.trabalhofinal.application.model.UsuarioAtual;
import com.projarc.trabalhofinal.domain.model.plano.PlanoDeVoo;
import com.projarc.trabalhofinal.domain.model.plano.Problema;

import java.util.List;

public interface CicloDeVidaInPort {
    List<Problema> validar(Integer id, UsuarioAtual usuarioAtual);
    PlanoDeVoo aprovar(Integer id, UsuarioAtual usuarioAtual);
    PlanoDeVoo abandonar(Integer id, UsuarioAtual usuarioAtual);
    PlanoDeVoo cancelar(Integer id, UsuarioAtual usuarioAtual);
}
