package com.projarc.trabalhofinal.registroaprovacoes.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Topologia do contrato C4: o consumidor declara fila, DLX, DLQ e bindings. */
@Configuration
public class TopologiaConfig {

    public static final String FILA = "registro.planos-aprovados";
    static final String EXCHANGE = "planos.aprovacoes";
    static final String ROUTING_KEY = "plano.aprovado.v1";
    static final String DLX = "planos.aprovacoes.dlx";
    static final String DLQ = "registro.planos-aprovados.dlq";

    // o exchange é do produtor, mas redeclarar (idempotente) deixa o registro subir antes da gestão sem falhar o binding
    @Bean
    TopicExchange aprovacoes() {
        return new TopicExchange(EXCHANGE);
    }

    @Bean
    FanoutExchange aprovacoesDlx() {
        return new FanoutExchange(DLX);
    }

    @Bean
    Queue planosAprovados() {
        return QueueBuilder.durable(FILA).deadLetterExchange(DLX).build();
    }

    @Bean
    Queue planosAprovadosDlq() {
        return QueueBuilder.durable(DLQ).build();
    }

    @Bean
    Binding filaNoExchange() {
        return BindingBuilder.bind(planosAprovados()).to(aprovacoes()).with(ROUTING_KEY);
    }

    @Bean
    Binding dlqNoDlx() {
        return BindingBuilder.bind(planosAprovadosDlq()).to(aprovacoesDlx());
    }
}
