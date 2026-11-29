package com.projarc.trabalhofinal.adapter.out.mensageria;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.List;

/** Topologia do produtor (contrato C4) e métrica da outbox. */
@Configuration
public class MensageriaConfig {

    static final String EXCHANGE = "planos.aprovacoes";
    static final String ROUTING_KEY = "plano.aprovado.v1";

    // mesmos argumentos da declaração do registro (durável, sem auto-delete): redeclarar é idempotente
    @Bean
    TopicExchange aprovacoes() {
        return new TopicExchange(EXCHANGE);
    }

    // GET /actuator/metrics/outbox.aprovacao?tag=status:PENDENTE
    @Bean
    MeterBinder outboxPorStatus(PublicacaoDeAprovacaoOutboxAdapter outbox) {
        return registro -> List.of("PENDENTE", "PUBLICADO").forEach(status ->
                Gauge.builder("outbox.aprovacao", () -> outbox.contar(status))
                        .tag("status", status)
                        .description("Linhas da outbox de aprovações por status")
                        .register(registro));
    }

    /** Liga o relay e a reconciliação; os testes desligam para chamar os métodos na hora certa. */
    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(name = "outbox.relay.agendado", havingValue = "true", matchIfMissing = true)
    static class Agendamento {
    }
}
