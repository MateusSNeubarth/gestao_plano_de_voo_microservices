package com.projarc.trabalhofinal.adapter.out.mensageria;

import com.projarc.trabalhofinal.adapter.out.mensageria.PublicacaoDeAprovacaoOutboxAdapter.Pendente;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Publica as linhas PENDENTE da outbox e só marca PUBLICADO com ack do broker e sem return (ADR 005).
 * shortcut: réplicas da gestão podem publicar a mesma linha ao mesmo tempo; o registro ignora a duplicata
 * (ADR 006). Trocar por SELECT ... FOR UPDATE SKIP LOCKED se a duplicata deixar de ser aceitável.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RelayDeAprovacoes {

    static final int LOTE = 50;

    private final PublicacaoDeAprovacaoOutboxAdapter outbox;
    private final RabbitTemplate rabbit;

    @Value("${outbox.relay.timeout-confirmacao}")
    private Duration timeoutConfirmacao;

    @Scheduled(fixedDelayString = "${outbox.relay.intervalo}")
    public void publicarPendentes() {
        outbox.pendentes(LOTE).forEach(this::publicar);
    }

    private void publicar(Pendente pendente) {
        var tentativa = pendente.tentativas() + 1;
        var correlacao = new CorrelationData(pendente.eventoId().toString());
        var mensagem = MessageBuilder.withBody(pendente.payload().getBytes(StandardCharsets.UTF_8))
                .setMessageId(pendente.eventoId().toString())
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
        try {
            rabbit.send(MensageriaConfig.EXCHANGE, MensageriaConfig.ROUTING_KEY, mensagem, correlacao);
            var confirmacao = correlacao.getFuture().get(timeoutConfirmacao.toMillis(), TimeUnit.MILLISECONDS);
            if (!confirmacao.ack()) {
                throw new IllegalStateException("nack do broker: " + confirmacao.reason());
            }
            // com mandatory, o return chega antes do ack: aceito pelo broker, mas sem fila para entregar
            if (correlacao.getReturned() != null) {
                throw new IllegalStateException("sem rota: " + correlacao.getReturned().getReplyText());
            }
            outbox.marcarPublicado(pendente.eventoId());
            log.atInfo().addKeyValue("eventoId", pendente.eventoId()).addKeyValue("planoId", pendente.planoId())
                    .addKeyValue("tentativa", tentativa)
                    .log("Aprovação publicada e confirmada pelo broker: planoId={}", pendente.planoId());
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            var erro = e.getClass().getSimpleName() + ": " + e.getMessage();
            outbox.registrarFalha(pendente.eventoId(), erro);
            log.atWarn().addKeyValue("eventoId", pendente.eventoId()).addKeyValue("planoId", pendente.planoId())
                    .addKeyValue("tentativa", tentativa).addKeyValue("erro", erro)
                    .log("Publicação não confirmada, continua PENDENTE: planoId={} erro={}", pendente.planoId(), erro);
        }
    }
}
