package com.projarc.trabalhofinal.registroaprovacoes.adapter.in.amqp;

import com.projarc.trabalhofinal.registroaprovacoes.adapter.out.persistence.RegistroAprovacaoJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// sem broker: chama o listener direto; a redelivery após exceção é do container (ack AUTO), coberta na demonstração
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "eureka.client.enabled=false"
})
class AprovacaoListenerTest {

    @Autowired
    AprovacaoListener listener;
    @MockitoSpyBean
    RegistroAprovacaoJpaRepository registros;
    @Autowired
    MockMvc mvc;

    String payload;

    @BeforeEach
    void setUp() throws IOException {
        registros.deleteAll();
        payload = new String(Objects.requireNonNull(getClass().getResourceAsStream("/plano-aprovado-v1.json")).readAllBytes());
    }

    Message mensagem() {
        return new Message(payload.getBytes(), new MessageProperties());
    }

    @Test
    void mesmaMensagemDuasVezesGeraUmRegistro() {
        listener.receber(mensagem());
        listener.receber(mensagem());

        assertThat(registros.count()).isEqualTo(1);
    }

    @Test
    void bancoIndisponivelNaoConfirmaEGravaNaReentrega() {
        doThrow(new DataAccessResourceFailureException("banco fora")).when(registros).saveAndFlush(any());

        // exceção propagada = mensagem não confirmada; o container reentrega
        assertThrows(DataAccessResourceFailureException.class, () -> listener.receber(mensagem()));
        assertThat(registros.count()).isZero();

        reset(registros); // banco volta
        listener.receber(mensagem());
        assertThat(registros.count()).isEqualTo(1);
    }

    @Test
    void consultaDevolveCopiaExataEListagemPaginada() throws Exception {
        listener.receber(mensagem());

        mvc.perform(get("/api/registros/planos/12"))
                .andExpect(status().isOk())
                .andExpect(content().string(payload));
        mvc.perform(get("/api/registros/planos/99")).andExpect(status().isNotFound());
        mvc.perform(get("/api/registros?page=0&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].planoId").value(12))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }
}
