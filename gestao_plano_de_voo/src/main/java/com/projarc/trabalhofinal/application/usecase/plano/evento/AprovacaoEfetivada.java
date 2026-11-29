package com.projarc.trabalhofinal.application.usecase.plano.evento;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record AprovacaoEfetivada(
        String versaoContrato,
        UUID eventoId,
        String tipo,
        Integer planoId,
        Instant aprovadoEm,
        String criador,
        PilotoV1 piloto,
        AeronaveV1 aeronave,
        String origem,
        String destino,
        LocalDateTime partidaPrevista,
        List<TrechoV1> trechos,
        List<ReservaV1> reservas) {

    public record PilotoV1(Integer id, String nome) {}

    public record AeronaveV1(String prefixo, String tipo, Integer velocidadeDeCruzeiro, Integer autonomia,
                             String companhiaAerea, Integer capacidadeMaxPassageiro,
                             Double capacidadeMaxCargaTn, String empresaResponsavelPelaManutencao) {}

    public record TrechoV1(int ordem, String aeroviaId, String origem, String destino, Integer distanciaKm,
                           Integer altitude, LocalDateTime entrada, LocalDateTime chegada,
                           String acaoNaChegada, Integer vaga, Integer permanenciaMinutos,
                           LocalDateTime fimPermanencia) {}

    public record ReservaV1(String tipo, String aeroviaId, Integer altitude,
                            String aeroporto, Integer vaga, LocalDateTime slot) {}
}