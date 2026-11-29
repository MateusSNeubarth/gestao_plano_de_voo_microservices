package com.projarc.trabalhofinal.application.usecase.plano.evento;

import com.projarc.trabalhofinal.application.usecase.plano.evento.AprovacaoEfetivada.AeronaveV1;
import com.projarc.trabalhofinal.application.usecase.plano.evento.AprovacaoEfetivada.PilotoV1;
import com.projarc.trabalhofinal.application.usecase.plano.evento.AprovacaoEfetivada.ReservaV1;
import com.projarc.trabalhofinal.application.usecase.plano.evento.AprovacaoEfetivada.TrechoV1;
import com.projarc.trabalhofinal.domain.model.aeronave.Aeronave;
import com.projarc.trabalhofinal.domain.model.aeronave.AeronaveComercialDeCarga;
import com.projarc.trabalhofinal.domain.model.aeronave.AeronaveComercialDePassageiro;
import com.projarc.trabalhofinal.domain.model.aeronave.AeronaveParticular;
import com.projarc.trabalhofinal.domain.model.plano.PlanoDeVoo;
import com.projarc.trabalhofinal.domain.model.plano.Trecho;
import com.projarc.trabalhofinal.domain.model.reserva.Reserva;
import com.projarc.trabalhofinal.domain.model.reserva.ReservaAerovia;
import com.projarc.trabalhofinal.domain.model.reserva.ReservaEstacionamento;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.IntStream;

@Component
@RequiredArgsConstructor
public class MontadorDeAprovacao {

    public static final String VERSAO_CONTRATO = "1";
    public static final String TIPO_EVENTO = "PLANO_APROVADO";

    private final Clock clock;

    public AprovacaoEfetivada montar(PlanoDeVoo plano) {
        int velocidade = plano.getAeronave().getVelocidadeDeCruzeiro();
        var trechos = plano.getPercurso().getTrechos();

        return new AprovacaoEfetivada(
                VERSAO_CONTRATO,
                eventoIdPara(plano.getId()),
                TIPO_EVENTO,
                plano.getId(),
                Instant.now(clock),
                null, // criador: preenchido quando a #6 entrar
                new PilotoV1(plano.getPiloto().getId(), plano.getPiloto().getNome()),
                aeronave(plano.getAeronave()),
                plano.getOrigem().getCodigo(),
                plano.getDestino().getCodigo(),
                plano.getDataHoraPartida(),
                IntStream.range(0, trechos.size())
                        .mapToObj(i -> trecho(i + 1, trechos.get(i), velocidade))
                        .toList(),
                plano.getReservas().stream().map(MontadorDeAprovacao::reserva).toList());
    }

    public static UUID eventoIdPara(Integer planoId) {
        return UUID.nameUUIDFromBytes(("plano-aprovado:" + planoId).getBytes(StandardCharsets.UTF_8));
    }

    private static TrechoV1 trecho(int ordem, Trecho trecho, int velocidade) {
        var aerovia = trecho.getAerovia();
        return new TrechoV1(
                ordem,
                aerovia.getId(),
                aerovia.getCodOrigem(),
                aerovia.getCodDestino(),
                aerovia.getDistanciaKm(),
                trecho.getAltitude(),
                trecho.getHorarioEntradaNaAerovia(),
                trecho.chegada(velocidade),
                trecho.getAcaoNaChegada().name(),
                trecho.getNumeroVagaPretendida(),
                trecho.getTempoPermanenciaMinutos(),
                trecho.fimDaPermanencia(velocidade).orElse(null));
    }

    private static AeronaveV1 aeronave(Aeronave a) {
        return switch (a) {
            case AeronaveComercialDePassageiro p -> new AeronaveV1(
                    p.getPrefixo(), "COMERCIAL_PASSAGEIRO", p.getVelocidadeDeCruzeiro(), p.getAutonomia(),
                    p.getCompanhiaAerea(), p.getCapacidadeMaxPassageiro(), null, null);
            case AeronaveComercialDeCarga c -> new AeronaveV1(
                    c.getPrefixo(), "COMERCIAL_CARGA", c.getVelocidadeDeCruzeiro(), c.getAutonomia(),
                    c.getCompanhiaAerea(), null, c.getCapacidadeMaxCargaTn(), null);
            case AeronaveParticular p -> new AeronaveV1(
                    p.getPrefixo(), "PARTICULAR", p.getVelocidadeDeCruzeiro(), p.getAutonomia(),
                    null, null, null, p.getEmpresaResponsavelPelaManutencao());
            default -> throw new IllegalStateException("Tipo de aeronave desconhecido: " + a.getClass());
        };
    }

    private static ReservaV1 reserva(Reserva r) {
        return switch (r) {
            case ReservaAerovia ra -> new ReservaV1(
                    "AEROVIA", ra.getAerovia().getId(), ra.getAltitude(), null, null, ra.getSlot());
            case ReservaEstacionamento re -> new ReservaV1(
                    "ESTACIONAMENTO", null, null, re.getAeroporto().getCodigo(), re.getNumeroVaga(), re.getSlot());
            default -> throw new IllegalStateException("Tipo de reserva desconhecido: " + r.getClass());
        };
    }
}