package com.projarc.trabalhofinal.adapter.out.mensageria;

import com.projarc.trabalhofinal.application.port.out.malha.RedeAereaPort;
import com.projarc.trabalhofinal.domain.model.malha.Aeroporto;
import com.projarc.trabalhofinal.domain.model.malha.Aerovia;

import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** Responde pelo cadastro da rede aérea com os dados da carga inicial (docs/dados-iniciais.md). */
final class RedeAereaDaCargaInicial {

    private static final Map<String, Integer> VAGAS = Map.of("POA", 41, "FLN", 16, "CWB", 26, "GRU", 115);
    private static final Map<String, Aerovia> AEROVIAS = Map.of(
            "R1", aerovia("R1", "POA", "FLN", 363),
            "R2", aerovia("R2", "POA", "GRU", 865),
            "R3", aerovia("R3", "GRU", "POA", 865),
            "R4", aerovia("R4", "FLN", "CWB", 245),
            "R5", aerovia("R5", "CWB", "FLN", 245),
            "R6", aerovia("R6", "CWB", "GRU", 360),
            "R7", aerovia("R7", "GRU", "CWB", 360),
            "R8", aerovia("R8", "FLN", "POA", 363));

    static void configurar(RedeAereaPort redeAereaPort) {
        when(redeAereaPort.buscarAerovia(anyString()))
                .thenAnswer(i -> Optional.ofNullable(AEROVIAS.get(i.<String>getArgument(0))));
        when(redeAereaPort.buscarAeroporto(anyString())).thenAnswer(i -> {
            String codigo = i.getArgument(0);
            return Optional.ofNullable(VAGAS.get(codigo))
                    .map(vagas -> Aeroporto.builder().codigo(codigo).nome(codigo).qtdVagas(vagas).build());
        });
    }

    private static Aerovia aerovia(String id, String origem, String destino, int distancia) {
        return Aerovia.builder().id(id).codOrigem(origem).codDestino(destino).distanciaKm(distancia).build();
    }

    private RedeAereaDaCargaInicial() {
    }
}
