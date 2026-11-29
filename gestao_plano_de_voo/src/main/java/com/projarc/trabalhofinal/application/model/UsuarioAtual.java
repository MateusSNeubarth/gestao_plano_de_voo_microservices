package com.projarc.trabalhofinal.application.model;

/** Identidade autenticada encaminhada pelo gateway para a aplicação. */
public record UsuarioAtual(String nome, String papel) {

    public UsuarioAtual {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException("O usuário autenticado deve ter um nome.");
        }
        if (papel == null || papel.isBlank()) {
            throw new IllegalArgumentException("O papel do usuário autenticado é obrigatório.");
        }
    }

    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(papel);
    }
}
