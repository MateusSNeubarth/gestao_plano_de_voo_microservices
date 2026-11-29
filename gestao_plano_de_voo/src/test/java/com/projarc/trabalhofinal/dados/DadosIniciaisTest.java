package com.projarc.trabalhofinal.dados;

import com.projarc.trabalhofinal.application.port.out.reserva.ReservaPort;
import com.projarc.trabalhofinal.application.usecase.plano.ValidadorDePlano;
import com.projarc.trabalhofinal.application.usecase.reserva.VerificacaoDeDisponibilidade;
import com.projarc.trabalhofinal.domain.model.aeronave.Aeronave;
import com.projarc.trabalhofinal.domain.model.aeronave.AeronaveComercialDeCarga;
import com.projarc.trabalhofinal.domain.model.aeronave.AeronaveComercialDePassageiro;
import com.projarc.trabalhofinal.domain.model.aeronave.AeronaveParticular;
import com.projarc.trabalhofinal.domain.model.aeronave.CatalogoDeRegrasPadrao;
import com.projarc.trabalhofinal.domain.model.malha.Aeroporto;
import com.projarc.trabalhofinal.domain.model.malha.Aerovia;
import com.projarc.trabalhofinal.domain.model.plano.AcaoNaChegada;
import com.projarc.trabalhofinal.domain.model.plano.Percurso;
import com.projarc.trabalhofinal.domain.model.plano.PlanoDeVoo;
import com.projarc.trabalhofinal.domain.model.plano.Status;
import com.projarc.trabalhofinal.domain.model.plano.Trecho;
import com.projarc.trabalhofinal.domain.model.plano.VerificacaoDeAutonomia;
import com.projarc.trabalhofinal.domain.model.plano.VerificacaoDeHorario;
import com.projarc.trabalhofinal.domain.model.plano.VerificacaoDeOperacao;
import com.projarc.trabalhofinal.domain.model.plano.VerificacaoDePercurso;
import com.projarc.trabalhofinal.domain.model.plano.VerificacaoDePouso;
import com.projarc.trabalhofinal.domain.model.reserva.Reserva;
import com.projarc.trabalhofinal.domain.model.reserva.ReservaAerovia;
import com.projarc.trabalhofinal.domain.model.reserva.ReservaEstacionamento;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:dadosiniciais;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
class DadosIniciaisTest {

    private static final LocalDateTime INICIO_REFERENCIA = LocalDateTime.of(2027, 1, 15, 0, 0);
    private static final LocalDateTime FIM_REFERENCIA = INICIO_REFERENCIA.plusDays(1);
    private static final List<String> AEROVIAS = List.of("R1", "R2", "R3", "R4", "R5", "R6", "R7", "R8");
    private static final Map<String, Integer> VAGAS_POR_AEROPORTO = Map.of(
            "POA", 41, "FLN", 16, "CWB", 26, "GRU", 115);
    private static final Map<String, Aerovia> AEROVIAS_INICIAIS = Map.of(
            "R1", aerovia("R1", "POA", "FLN", 363),
            "R2", aerovia("R2", "POA", "GRU", 865),
            "R3", aerovia("R3", "GRU", "POA", 865),
            "R4", aerovia("R4", "FLN", "CWB", 245),
            "R5", aerovia("R5", "CWB", "FLN", 245),
            "R6", aerovia("R6", "CWB", "GRU", 360),
            "R7", aerovia("R7", "GRU", "CWB", 360),
            "R8", aerovia("R8", "FLN", "POA", 363));

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void iniciaComPlanosAprovadosReservasConsistentesERecursosLivres() {
        assertEquals(7, jdbc.queryForObject(
                "SELECT COUNT(*) FROM plano_de_voo WHERE id BETWEEN 101 AND 107 AND status = 'APROVADO'",
                Integer.class));
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM plano_de_voo WHERE id IN (108, 109) AND status = 'EDICAO'",
                Integer.class));

        Integer aeroviasOcupadas = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT aerovia_id) FROM reserva " +
                        "WHERE tipo = 'AEROVIA' AND slot >= ? AND slot < ?",
                Integer.class, INICIO_REFERENCIA, FIM_REFERENCIA);
        assertTrue(aeroviasOcupadas >= 5, "pelo menos cinco aerovias devem ter reserva na data de referência");

        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM reserva r JOIN plano_de_voo p ON p.id = r.plano_id " +
                        "WHERE p.status <> 'APROVADO'",
                Integer.class), "planos em edição não podem reservar recursos");
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM (SELECT aerovia_id, altitude, slot FROM reserva WHERE tipo = 'AEROVIA' " +
                        "GROUP BY aerovia_id, altitude, slot HAVING COUNT(*) > 1) conflitos",
                Integer.class), "não pode haver conflito de altitude e slot");
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM (SELECT codigo_aeroporto, numero_vaga, slot FROM reserva " +
                        "WHERE tipo = 'ESTACIONAMENTO' GROUP BY codigo_aeroporto, numero_vaga, slot " +
                        "HAVING COUNT(*) > 1) conflitos",
                Integer.class), "não pode haver conflito de vaga e slot");
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM reserva r WHERE r.tipo = 'AEROVIA' AND NOT EXISTS " +
                        "(SELECT 1 FROM trecho t WHERE t.plano_id = r.plano_id " +
                        "AND t.aerovia_id = r.aerovia_id AND t.altitude = r.altitude)",
                Integer.class), "toda reserva de aerovia deve corresponder a um trecho do plano");

        assertEquals(reservasAeroviaEsperadas(), reservasAeroviaCarregadas());
        assertEquals(reservasEstacionamentoEsperadas(), reservasEstacionamentoCarregadas());

        for (String aerovia : AEROVIAS) {
            Integer altitudesOcupadas = jdbc.queryForObject(
                    "SELECT COUNT(DISTINCT altitude) FROM reserva WHERE tipo = 'AEROVIA' AND aerovia_id = ? " +
                            "AND slot >= ? AND slot < ?",
                    Integer.class, aerovia, INICIO_REFERENCIA, FIM_REFERENCIA);
            assertTrue(altitudesOcupadas < 11, "deve existir altitude livre em " + aerovia);
        }

        for (var aeroporto : VAGAS_POR_AEROPORTO.entrySet()) {
            Integer maximoOcupadoNoSlot = jdbc.queryForObject(
                    "SELECT COALESCE(MAX(quantidade), 0) FROM (SELECT COUNT(DISTINCT numero_vaga) quantidade " +
                            "FROM reserva WHERE tipo = 'ESTACIONAMENTO' AND codigo_aeroporto = ? " +
                            "GROUP BY slot) ocupacao",
                    Integer.class, aeroporto.getKey());
            assertTrue(maximoOcupadoNoSlot < aeroporto.getValue(),
                    "deve existir vaga livre em " + aeroporto.getKey());
        }

        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version IN ('30', '31') AND success = TRUE",
                Integer.class), "Flyway deve registrar uma execução de cada migração da carga");

        List<Integer> idsAprovados = jdbc.queryForList(
                "SELECT id FROM plano_de_voo WHERE id BETWEEN 101 AND 107 AND status = 'APROVADO' ORDER BY id",
                Integer.class);
        assertEquals(List.of(101, 102, 103, 104, 105, 106, 107), idsAprovados);

        Set<String> rotasReservadas = new HashSet<>(jdbc.queryForList(
                "SELECT DISTINCT aerovia_id FROM reserva WHERE tipo = 'AEROVIA' AND slot >= ? AND slot < ?",
                String.class, INICIO_REFERENCIA, FIM_REFERENCIA));
        assertTrue(rotasReservadas.containsAll(List.of("R1", "R2", "R3", "R4", "R5", "R8")));
    }

    @Test
    void planosAprovadosDaCargaPassamPelasRegrasDeValidacao() {
        var validador = validadorSemReservasPreexistentes();
        for (int id = 101; id <= 107; id++) {
            var plano = carregarPlano(id);
            assertTrue(validador.validar(plano).isEmpty(), "plano aprovado " + id + " deve ser válido");
        }
    }

    @Test
    void planosEmEdicaoIncluemUmValidoEOutroComAutonomiaInsuficiente() {
        var validador = validadorSemReservasPreexistentes();
        assertTrue(validador.validar(carregarPlano(108)).isEmpty(), "plano 108 deve ser válido");
        assertTrue(validador.validar(carregarPlano(109)).stream()
                        .anyMatch(problema -> problema.codigo().equals("AUTONOMIA_INSUFICIENTE")),
                "plano 109 deve falhar por autonomia insuficiente");
    }

    private PlanoDeVoo carregarPlano(int id) {
        var dados = jdbc.queryForObject(
                "SELECT status, data_hora_partida, aeronave_prefixo, codigo_origem, codigo_destino " +
                        "FROM plano_de_voo WHERE id = ?",
                (rs, row) -> new DadosPlano(Status.valueOf(rs.getString("status")),
                        rs.getObject("data_hora_partida", LocalDateTime.class), rs.getString("aeronave_prefixo"),
                        rs.getString("codigo_origem"), rs.getString("codigo_destino")), id);
        var trechos = jdbc.query(
                "SELECT aerovia_id, altitude, horario_entrada_na_aerovia, acao_na_chegada, " +
                        "numero_vaga_pretendida, tempo_permanencia_minutos FROM trecho " +
                        "WHERE plano_id = ? ORDER BY ordem",
                (rs, row) -> Trecho.builder()
                        .aerovia(AEROVIAS_INICIAIS.get(rs.getString("aerovia_id")))
                        .altitude(rs.getInt("altitude"))
                        .horarioEntradaNaAerovia(rs.getObject("horario_entrada_na_aerovia", LocalDateTime.class))
                        .acaoNaChegada(AcaoNaChegada.valueOf(rs.getString("acao_na_chegada")))
                        .numeroVagaPretendida((Integer) rs.getObject("numero_vaga_pretendida"))
                        .tempoPermanenciaMinutos((Integer) rs.getObject("tempo_permanencia_minutos"))
                        .build(), id);
        return PlanoDeVoo.builder()
                .id(id)
                .status(dados.status())
                .dataHoraPartida(dados.partida())
                .aeronave(aeronave(dados.aeronave()))
                .origem(Aeroporto.builder().codigo(dados.origem()).build())
                .destino(Aeroporto.builder().codigo(dados.destino()).build())
                .percurso(Percurso.builder().trechos(trechos).build())
                .build();
    }

    private ValidadorDePlano validadorSemReservasPreexistentes() {
        var reservaPort = new ReservaPort() {
            @Override
            public List<ReservaAerovia> getReservasDeAerovia(String aeroviaId, java.util.Collection<LocalDateTime> slots) {
                return List.of();
            }

            @Override
            public List<ReservaEstacionamento> getReservasDeEstacionamento(String codigoAeroporto, java.util.Collection<LocalDateTime> slots) {
                return List.of();
            }

            @Override
            public List<Reserva> createReservas(Integer planoId, List<Reserva> reservas) {
                return List.of();
            }

            @Override
            public void deleteReservas(Integer planoId) {}
        };
        return new ValidadorDePlano(List.of(
                new VerificacaoDePercurso(),
                new VerificacaoDeHorario(),
                new VerificacaoDeAutonomia(),
                new VerificacaoDeOperacao(new CatalogoDeRegrasPadrao()),
                new VerificacaoDePouso(),
                new VerificacaoDeDisponibilidade(reservaPort)));
    }

    private Aeronave aeronave(String prefixo) {
        return switch (prefixo) {
            case "PR-GOL" -> AeronaveComercialDePassageiro.builder()
                    .prefixo(prefixo).velocidadeDeCruzeiro(850).autonomia(5000)
                    .companhiaAerea("GOL").capacidadeMaxPassageiro(180).build();
            case "PR-CRG" -> AeronaveComercialDeCarga.builder()
                    .prefixo(prefixo).velocidadeDeCruzeiro(800).autonomia(6000)
                    .companhiaAerea("LATAM Cargo").capacidadeMaxCargaTn(40.0).build();
            case "PT-ABC" -> AeronaveParticular.builder()
                    .prefixo(prefixo).velocidadeDeCruzeiro(300).autonomia(1500)
                    .empresaResponsavelPelaManutencao("Manutencao Sul").build();
            default -> throw new IllegalArgumentException("Aeronave da carga não esperada: " + prefixo);
        };
    }

    private static Aerovia aerovia(String id, String origem, String destino, int distancia) {
        return Aerovia.builder().id(id).codOrigem(origem).codDestino(destino).distanciaKm(distancia).build();
    }

    private Set<ReservaAeroviaEsperada> reservasAeroviaCarregadas() {
        return jdbc.query("SELECT plano_id, aerovia_id, altitude, slot FROM reserva WHERE tipo = 'AEROVIA'",
                        (rs, row) -> new ReservaAeroviaEsperada(rs.getInt("plano_id"), rs.getString("aerovia_id"),
                                rs.getInt("altitude"), rs.getObject("slot", LocalDateTime.class)))
                .stream().collect(Collectors.toSet());
    }

    private Set<ReservaEstacionamentoEsperada> reservasEstacionamentoCarregadas() {
        return jdbc.query("SELECT plano_id, codigo_aeroporto, numero_vaga, slot FROM reserva WHERE tipo = 'ESTACIONAMENTO'",
                        (rs, row) -> new ReservaEstacionamentoEsperada(rs.getInt("plano_id"),
                                rs.getString("codigo_aeroporto"), rs.getInt("numero_vaga"),
                                rs.getObject("slot", LocalDateTime.class)))
                .stream().collect(Collectors.toSet());
    }

    private Set<ReservaAeroviaEsperada> reservasAeroviaEsperadas() {
        return Set.of(
                new ReservaAeroviaEsperada(101, "R1", 28000, dataHora(15, 7)),
                new ReservaAeroviaEsperada(102, "R4", 28000, dataHora(15, 9)),
                new ReservaAeroviaEsperada(103, "R5", 28000, dataHora(15, 11)),
                new ReservaAeroviaEsperada(104, "R8", 28000, dataHora(15, 13)),
                new ReservaAeroviaEsperada(105, "R2", 25000, dataHora(15, 1)),
                new ReservaAeroviaEsperada(105, "R2", 25000, dataHora(15, 2)),
                new ReservaAeroviaEsperada(106, "R3", 25000, dataHora(15, 3)),
                new ReservaAeroviaEsperada(106, "R3", 25000, dataHora(15, 4)),
                new ReservaAeroviaEsperada(107, "R1", 29000, dataHora(16, 8)));
    }

    private Set<ReservaEstacionamentoEsperada> reservasEstacionamentoEsperadas() {
        return Set.of(
                new ReservaEstacionamentoEsperada(101, "FLN", 1, dataHora(15, 7)),
                new ReservaEstacionamentoEsperada(101, "FLN", 1, dataHora(15, 8)),
                new ReservaEstacionamentoEsperada(102, "CWB", 1, dataHora(15, 9)),
                new ReservaEstacionamentoEsperada(102, "CWB", 1, dataHora(15, 10)),
                new ReservaEstacionamentoEsperada(103, "FLN", 2, dataHora(15, 11)),
                new ReservaEstacionamentoEsperada(103, "FLN", 2, dataHora(15, 12)),
                new ReservaEstacionamentoEsperada(104, "POA", 1, dataHora(15, 13)),
                new ReservaEstacionamentoEsperada(104, "POA", 1, dataHora(15, 14)),
                new ReservaEstacionamentoEsperada(105, "GRU", 1, dataHora(15, 2)),
                new ReservaEstacionamentoEsperada(106, "POA", 2, dataHora(15, 4)),
                new ReservaEstacionamentoEsperada(107, "FLN", 1, dataHora(16, 8)),
                new ReservaEstacionamentoEsperada(107, "FLN", 1, dataHora(16, 9)));
    }

    private LocalDateTime dataHora(int dia, int hora) {
        return LocalDateTime.of(2027, 1, dia, hora, 0);
    }

    private record DadosPlano(Status status, LocalDateTime partida, String aeronave, String origem, String destino) {}

    private record ReservaAeroviaEsperada(int planoId, String aerovia, int altitude, LocalDateTime slot) {}

    private record ReservaEstacionamentoEsperada(int planoId, String aeroporto, int vaga, LocalDateTime slot) {}
}
