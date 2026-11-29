package com.projarc.trabalhofinal.adapter.out.mensageria;

import com.projarc.trabalhofinal.application.model.UsuarioAtual;
import com.projarc.trabalhofinal.application.port.in.plano.CicloDeVidaInPort;
import com.projarc.trabalhofinal.application.port.out.malha.RedeAereaPort;
import com.projarc.trabalhofinal.application.usecase.plano.ReconciliacaoDeAprovacoes;
import com.projarc.trabalhofinal.application.usecase.plano.evento.MontadorDeAprovacao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:outbox;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
class OutboxDeAprovacaoTest {

    private static final int PLANO_VALIDO_EM_EDICAO = 108;
    private static final UsuarioAtual ADMIN = new UsuarioAtual("admin", "ADMIN");

    @Autowired
    private CicloDeVidaInPort cicloDeVida;

    @Autowired
    private ReconciliacaoDeAprovacoes reconciliacao;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper json;

    @MockitoBean
    private RedeAereaPort redeAereaPort;

    @MockitoSpyBean
    private PublicacaoDeAprovacaoOutboxAdapter outbox;

    @BeforeEach
    void redeAerea() {
        RedeAereaDaCargaInicial.configurar(redeAereaPort);
    }

    @Test
    void aprovacaoGravaPlanoReservasEOutboxJuntosOuNada() {
        doThrow(new DataAccessResourceFailureException("outbox indisponível")).when(outbox).registrar(any());

        assertThatThrownBy(() -> cicloDeVida.aprovar(PLANO_VALIDO_EM_EDICAO, ADMIN))
                .isInstanceOf(DataAccessResourceFailureException.class);
        assertThat(status(PLANO_VALIDO_EM_EDICAO)).isEqualTo("EDICAO");
        assertThat(reservas(PLANO_VALIDO_EM_EDICAO)).isZero();
        assertThat(linhasDaOutbox(PLANO_VALIDO_EM_EDICAO)).isZero();

        reset(outbox);
        cicloDeVida.aprovar(PLANO_VALIDO_EM_EDICAO, ADMIN);

        assertThat(status(PLANO_VALIDO_EM_EDICAO)).isEqualTo("APROVADO");
        assertThat(reservas(PLANO_VALIDO_EM_EDICAO)).isPositive();
        var linha = jdbc.queryForMap("SELECT * FROM outbox_aprovacao WHERE plano_id = ?", PLANO_VALIDO_EM_EDICAO);
        assertThat(linha.get("status")).isEqualTo("PENDENTE");
        assertThat(linha.get("tentativas")).isEqualTo(0);
        assertThat(linha.get("evento_id")).isEqualTo(MontadorDeAprovacao.eventoIdPara(PLANO_VALIDO_EM_EDICAO));

        // os campos que o AprovacaoListener do registro lê, nos formatos que ele espera
        var evento = json.readTree((String) linha.get("payload"));
        assertThat(UUID.fromString(evento.get("eventoId").asString()))
                .isEqualTo(MontadorDeAprovacao.eventoIdPara(PLANO_VALIDO_EM_EDICAO));
        assertThat(evento.get("planoId").asInt()).isEqualTo(PLANO_VALIDO_EM_EDICAO);
        assertThat(evento.get("versaoContrato").asString()).isEqualTo("1");
        Instant.parse(evento.get("aprovadoEm").asString());
        LocalDateTime.parse(evento.get("partidaPrevista").asString());
        assertThat(evento.get("origem").asString()).isEqualTo("POA");
        assertThat(evento.get("trechos").get(0).get("aeroviaId").asString()).isEqualTo("R1");
    }

    @Test
    void reconciliacaoColocaPlanosAprovadosDaCargaNaOutboxUmaVez() {
        reconciliacao.reconciliar();
        reconciliacao.reconciliar();

        IntStream.rangeClosed(101, 107).forEach(planoId -> {
            assertThat(linhasDaOutbox(planoId)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT evento_id FROM outbox_aprovacao WHERE plano_id = ?",
                    UUID.class, planoId)).isEqualTo(MontadorDeAprovacao.eventoIdPara(planoId));
        });
        assertThat(linhasDaOutbox(109)).isZero();
    }

    private String status(int planoId) {
        return jdbc.queryForObject("SELECT status FROM plano_de_voo WHERE id = ?", String.class, planoId);
    }

    private int reservas(int planoId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM reserva WHERE plano_id = ?", Integer.class, planoId);
    }

    private int linhasDaOutbox(int planoId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM outbox_aprovacao WHERE plano_id = ?", Integer.class, planoId);
    }
}
