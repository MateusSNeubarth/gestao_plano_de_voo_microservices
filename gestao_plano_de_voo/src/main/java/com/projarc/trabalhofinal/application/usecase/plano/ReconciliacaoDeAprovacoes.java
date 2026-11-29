package com.projarc.trabalhofinal.application.usecase.plano;

import com.projarc.trabalhofinal.application.port.out.plano.PlanoDeVooPort;
import com.projarc.trabalhofinal.application.port.out.plano.PublicacaoDeAprovacaoPort;
import com.projarc.trabalhofinal.application.usecase.plano.evento.MontadorDeAprovacao;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Planos aprovados sem passar por aprovar() (carga inicial, bases anteriores à outbox) entram pelo
 * mesmo fluxo de publicação. Roda a cada ciclo do relay: com o cadastro da rede fora, tenta de novo
 * no próximo; normalmente a consulta volta vazia.
 * aprovadoEm sai com o instante da reconciliação: o plano não guarda quando foi aprovado.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReconciliacaoDeAprovacoes {

    private final PlanoDeVooPort planoDeVooPort;
    private final PublicacaoDeAprovacaoPort publicacaoDeAprovacaoPort;
    private final MontadorDeAprovacao montadorDeAprovacao;

    @Scheduled(fixedDelayString = "${outbox.relay.intervalo}")
    public void reconciliar() {
        for (var planoId : publicacaoDeAprovacaoPort.planosAprovadosSemPublicacao()) {
            try {
                publicacaoDeAprovacaoPort.registrar(montadorDeAprovacao.montar(planoDeVooPort.getPlanoDeVoo(planoId)));
                log.info("Aprovação reconciliada na outbox: planoId={}", planoId);
            } catch (DataIntegrityViolationException e) {
                // PLANO_ID UNIQUE: outra réplica reconciliou o mesmo plano primeiro
                log.info("Aprovação já estava na outbox: planoId={}", planoId);
            } catch (RuntimeException e) {
                log.warn("Reconciliação adiada: planoId={} erro={}", planoId, e.toString());
            }
        }
    }
}
