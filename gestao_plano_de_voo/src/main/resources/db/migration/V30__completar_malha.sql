-- Malha inicial conforme a tabela da Parte 1 do enunciado.
INSERT INTO AEROPORTO (CODIGO, NOME, QTD_VAGAS)
VALUES ('GRU', 'Aeroporto Internacional de São Paulo/Guarulhos', 115);

INSERT INTO AEROVIA (ID, CODIGO_ORIGEM, CODIGO_DESTINO, DISTANCIA_KM)
VALUES ('R2', 'POA', 'GRU', 865),
       ('R3', 'GRU', 'POA', 865),
       ('R6', 'CWB', 'GRU', 360),
       ('R7', 'GRU', 'CWB', 360);
