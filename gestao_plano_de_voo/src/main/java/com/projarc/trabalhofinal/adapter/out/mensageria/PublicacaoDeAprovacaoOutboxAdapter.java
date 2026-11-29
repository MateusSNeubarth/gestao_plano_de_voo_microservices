package com.projarc.trabalhofinal.adapter.out.mensageria;

import com.projarc.trabalhofinal.application.port.out.plano.PublicacaoDeAprovacaoPort;
import com.projarc.trabalhofinal.application.usecase.plano.evento.AprovacaoEfetivada;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

/**
 * Outbox da aprovação (ADR 005). O JdbcTemplate usa a conexão da transação JPA corrente,
 * então o INSERT de {@link #registrar} é confirmado ou desfeito junto com o plano e as reservas.
 */
@Component
@RequiredArgsConstructor
public class PublicacaoDeAprovacaoOutboxAdapter implements PublicacaoDeAprovacaoPort {

    public record Pendente(UUID eventoId, Integer planoId, String payload, int tentativas) {}

    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    @Override
    public void registrar(AprovacaoEfetivada evento) {
        jdbc.update("INSERT INTO OUTBOX_APROVACAO (EVENTO_ID, PLANO_ID, PAYLOAD) VALUES (?, ?, ?)",
                evento.eventoId(), evento.planoId(), json.writeValueAsString(evento));
    }

    @Override
    public List<Integer> planosAprovadosSemPublicacao() {
        return jdbc.queryForList("""
                SELECT P.ID FROM PLANO_DE_VOO P
                WHERE P.STATUS = 'APROVADO'
                  AND NOT EXISTS (SELECT 1 FROM OUTBOX_APROVACAO O WHERE O.PLANO_ID = P.ID)
                ORDER BY P.ID""", Integer.class);
    }

    public List<Pendente> pendentes(int limite) {
        return jdbc.query("""
                SELECT EVENTO_ID, PLANO_ID, PAYLOAD, TENTATIVAS FROM OUTBOX_APROVACAO
                WHERE STATUS = 'PENDENTE' ORDER BY CRIADO_EM, PLANO_ID LIMIT ?""",
                (rs, i) -> new Pendente(rs.getObject(1, UUID.class), rs.getInt(2), rs.getString(3), rs.getInt(4)),
                limite);
    }

    public void marcarPublicado(UUID eventoId) {
        jdbc.update("""
                UPDATE OUTBOX_APROVACAO SET STATUS = 'PUBLICADO', TENTATIVAS = TENTATIVAS + 1,
                    ULTIMO_ERRO = NULL, PUBLICADO_EM = CURRENT_TIMESTAMP
                WHERE EVENTO_ID = ?""", eventoId);
    }

    public void registrarFalha(UUID eventoId, String erro) {
        jdbc.update("UPDATE OUTBOX_APROVACAO SET TENTATIVAS = TENTATIVAS + 1, ULTIMO_ERRO = ? WHERE EVENTO_ID = ?",
                erro, eventoId);
    }

    public long contar(String status) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM OUTBOX_APROVACAO WHERE STATUS = ?", Long.class, status);
    }
}
