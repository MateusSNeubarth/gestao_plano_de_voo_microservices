package com.projarc.trabalhofinal.registroaprovacoes.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RegistroAprovacaoJpaRepository extends JpaRepository<RegistroAprovacaoEntity, Long> {
    Optional<RegistroAprovacaoEntity> findByPlanoId(Integer planoId);

    boolean existsByEventoIdOrPlanoId(UUID eventoId, Integer planoId);
}
