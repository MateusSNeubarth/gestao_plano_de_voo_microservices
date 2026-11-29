package com.projarc.trabalhofinal.registroaprovacoes.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@Entity
@Table(name = "registro_aprovacao")
@NoArgsConstructor
@AllArgsConstructor
public class RegistroAprovacaoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private UUID eventoId;
    @Column(nullable = false, unique = true)
    private Integer planoId;
    @Column(nullable = false)
    private String versaoContrato;
    @Column(nullable = false)
    private Instant aprovadoEm;
    @Column(nullable = false)
    private String origem;
    @Column(nullable = false)
    private String destino;
    @Column(nullable = false)
    private LocalDateTime partidaPrevista;
    private String criador;
    @Column(nullable = false)
    private String payload;
    @Column(nullable = false)
    private Instant recebidoEm;
}
