package com.projarc.trabalhofinal.registroaprovacoes.adapter.in.rest;

import com.projarc.trabalhofinal.registroaprovacoes.adapter.out.persistence.RegistroAprovacaoJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/registros")
@RequiredArgsConstructor
public class RegistroController {

    private final RegistroAprovacaoJpaRepository registros;

    public record ResumoRegistro(Integer planoId, UUID eventoId, Instant aprovadoEm,
                                 String origem, String destino, LocalDateTime partidaPrevista) {}

    @GetMapping
    public PagedModel<ResumoRegistro> listar(@PageableDefault(sort = "id") Pageable pagina) {
        return new PagedModel<>(registros.findAll(pagina).map(r -> new ResumoRegistro(
                r.getPlanoId(), r.getEventoId(), r.getAprovadoEm(),
                r.getOrigem(), r.getDestino(), r.getPartidaPrevista())));
    }

    // devolve o corpo recebido sem reserializar: a cópia exata da mensagem C4
    @GetMapping("/planos/{planoId}")
    public ResponseEntity<String> buscarPorPlano(@PathVariable Integer planoId) {
        return registros.findByPlanoId(planoId)
                .map(r -> ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(r.getPayload()))
                .orElse(ResponseEntity.notFound().build());
    }
}
