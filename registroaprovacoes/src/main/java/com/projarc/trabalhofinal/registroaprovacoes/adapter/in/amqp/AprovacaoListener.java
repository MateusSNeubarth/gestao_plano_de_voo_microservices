package com.projarc.trabalhofinal.registroaprovacoes.adapter.in.amqp;

import com.projarc.trabalhofinal.registroaprovacoes.adapter.out.persistence.RegistroAprovacaoEntity;
import com.projarc.trabalhofinal.registroaprovacoes.adapter.out.persistence.RegistroAprovacaoJpaRepository;
import com.projarc.trabalhofinal.registroaprovacoes.config.TopologiaConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Ack AUTO: o container só confirma quando este método retorna. Sem @Transactional, o saveAndFlush
 * faz commit na própria transação antes do retorno, então a confirmação sempre vem depois da gravação.
 * Exceção = não confirmado; retentativa e DLQ ficam em spring.rabbitmq.listener.simple.retry.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AprovacaoListener {

    private final RegistroAprovacaoJpaRepository registros;
    private final JsonMapper json;
    private final Clock clock = Clock.systemUTC();

    @RabbitListener(queues = TopologiaConfig.FILA)
    public void receber(Message mensagem) {
        String payload = new String(mensagem.getBody(), StandardCharsets.UTF_8);
        JsonNode evento = json.readTree(payload);
        RegistroAprovacaoEntity registro = RegistroAprovacaoEntity.builder()
                .eventoId(UUID.fromString(evento.get("eventoId").asString()))
                .planoId(evento.get("planoId").asInt())
                .versaoContrato(evento.get("versaoContrato").asString())
                .aprovadoEm(Instant.parse(evento.get("aprovadoEm").asString()))
                .origem(evento.get("origem").asString())
                .destino(evento.get("destino").asString())
                .partidaPrevista(LocalDateTime.parse(evento.get("partidaPrevista").asString()))
                .criador(evento.path("criador").asString(null))
                .payload(payload)
                .recebidoEm(Instant.now(clock))
                .build();
        try {
            registros.saveAndFlush(registro);
            log.info("Aprovação registrada: eventoId={} planoId={}", registro.getEventoId(), registro.getPlanoId());
        } catch (DataIntegrityViolationException e) {
            // a UNIQUE decide a corrida entre entregas; qualquer outra violação não é duplicata e não pode ser confirmada
            if (!registros.existsByEventoIdOrPlanoId(registro.getEventoId(), registro.getPlanoId())) throw e;
            log.info("Duplicata ignorada: eventoId={} planoId={}", registro.getEventoId(), registro.getPlanoId());
        }
    }
}
