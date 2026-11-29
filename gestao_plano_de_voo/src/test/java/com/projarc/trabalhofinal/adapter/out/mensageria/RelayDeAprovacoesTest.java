package com.projarc.trabalhofinal.adapter.out.mensageria;

import com.projarc.trabalhofinal.application.port.out.malha.RedeAereaPort;
import com.projarc.trabalhofinal.application.usecase.plano.ReconciliacaoDeAprovacoes;
import com.projarc.trabalhofinal.application.usecase.plano.evento.MontadorDeAprovacao;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("local")
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:relay;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
class RelayDeAprovacoesTest {

    private static final String FILA = "teste.planos-aprovados";
    private static final int PLANOS_DA_CARGA = 7;

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbitmq = new RabbitMQContainer("rabbitmq:4.1-management");

    @Autowired
    private ReconciliacaoDeAprovacoes reconciliacao;

    @Autowired
    private RelayDeAprovacoes relay;

    @Autowired
    private PublicacaoDeAprovacaoOutboxAdapter outbox;

    @Autowired
    private CachingConnectionFactory connectionFactory;

    @Autowired
    private AmqpAdmin admin;

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private RedeAereaPort redeAereaPort;

    @Test
    void publicaSoComAckERoteamentoEContinuaPendenteEnquantoNaoConsegue() {
        RedeAereaDaCargaInicial.configurar(redeAereaPort);
        reconciliacao.reconciliar();
        assertThat(outbox.contar("PENDENTE")).isEqualTo(PLANOS_DA_CARGA);

        // broker fora
        var porta = connectionFactory.getPort();
        connectionFactory.setPort(1);
        connectionFactory.resetConnection();
        relay.publicarPendentes();
        assertThat(outbox.contar("PENDENTE")).isEqualTo(PLANOS_DA_CARGA);
        assertThat(jdbc.queryForObject("SELECT MIN(tentativas) FROM outbox_aprovacao", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM outbox_aprovacao WHERE ultimo_erro IS NULL", Integer.class))
                .isZero();

        // broker de volta, mas sem fila ligada ao exchange: return, não é publicação
        connectionFactory.setPort(porta);
        connectionFactory.resetConnection();
        relay.publicarPendentes();
        assertThat(outbox.contar("PENDENTE")).isEqualTo(PLANOS_DA_CARGA);
        assertThat(jdbc.queryForList("SELECT ultimo_erro FROM outbox_aprovacao", String.class))
                .allMatch(erro -> erro.contains("sem rota"));

        // com a fila do consumidor: ack → PUBLICADO
        var fila = new Queue(FILA);
        admin.declareQueue(fila);
        admin.declareBinding(BindingBuilder.bind(fila).to(new TopicExchange(MensageriaConfig.EXCHANGE))
                .with(MensageriaConfig.ROUTING_KEY));
        relay.publicarPendentes();
        assertThat(outbox.contar("PUBLICADO")).isEqualTo(PLANOS_DA_CARGA);
        assertThat(outbox.contar("PENDENTE")).isZero();

        var mensagem = rabbit.receive(FILA, 5000);
        assertThat(mensagem).isNotNull();
        var propriedades = mensagem.getMessageProperties();
        assertThat(propriedades.getReceivedDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        var planoId = jdbc.queryForObject("SELECT plano_id FROM outbox_aprovacao WHERE evento_id = CAST(? AS UUID)",
                Integer.class, propriedades.getMessageId());
        assertThat(propriedades.getMessageId()).isEqualTo(MontadorDeAprovacao.eventoIdPara(planoId).toString());
        assertThat(new String(mensagem.getBody(), StandardCharsets.UTF_8)).isEqualTo(
                jdbc.queryForObject("SELECT payload FROM outbox_aprovacao WHERE plano_id = ?", String.class, planoId));
    }
}
