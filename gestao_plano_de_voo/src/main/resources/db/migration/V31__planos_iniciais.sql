-- IDs dos planos aprovados são explícitos e estáveis para o eventoId da aprovação.
INSERT INTO PLANO_DE_VOO (ID, STATUS, DATA_HORA_PARTIDA, AERONAVE_PREFIXO, PILOTO_ID, CODIGO_ORIGEM, CODIGO_DESTINO, CRIADOR)
VALUES (101, 'APROVADO', '2027-01-15 07:00:00', 'PR-GOL', 1, 'POA', 'FLN', 'usuario'),
       (102, 'APROVADO', '2027-01-15 09:00:00', 'PR-GOL', 1, 'FLN', 'CWB', 'usuario'),
       (103, 'APROVADO', '2027-01-15 11:00:00', 'PR-GOL', 1, 'CWB', 'FLN', 'usuario'),
       (104, 'APROVADO', '2027-01-15 13:00:00', 'PR-GOL', 1, 'FLN', 'POA', 'usuario'),
       (105, 'APROVADO', '2027-01-15 01:00:00', 'PR-CRG', 2, 'POA', 'GRU', 'usuario'),
       (106, 'APROVADO', '2027-01-15 03:00:00', 'PR-CRG', 2, 'GRU', 'POA', 'usuario'),
       (107, 'APROVADO', '2027-01-16 08:00:00', 'PR-GOL', 1, 'POA', 'FLN', 'usuario'),
       (108, 'EDICAO',   '2027-01-15 17:00:00', 'PT-ABC', 1, 'POA', 'FLN', 'usuario'),
       (109, 'EDICAO',   '2027-01-15 19:00:00', 'PT-ABC', 2, 'POA', 'FLN', 'usuario');

INSERT INTO TRECHO (PLANO_ID, ORDEM, AEROVIA_ID, ALTITUDE, HORARIO_ENTRADA_NA_AEROVIA,
                    ACAO_NA_CHEGADA, NUMERO_VAGA_PRETENDIDA, TEMPO_PERMANENCIA_MINUTOS)
VALUES (101, 0, 'R1', 28000, '2027-01-15 07:00:00', 'POUSO', 1, 45),
       (102, 0, 'R4', 28000, '2027-01-15 09:00:00', 'POUSO', 1, 45),
       (103, 0, 'R5', 28000, '2027-01-15 11:00:00', 'POUSO', 2, 45),
       (104, 0, 'R8', 28000, '2027-01-15 13:00:00', 'POUSO', 1, 45),
       (105, 0, 'R2', 25000, '2027-01-15 01:00:00', 'POUSO', 1, 45),
       (106, 0, 'R3', 25000, '2027-01-15 03:00:00', 'POUSO', 2, 45),
       (107, 0, 'R1', 29000, '2027-01-16 08:00:00', 'POUSO', 1, 45),
       (108, 0, 'R1', 27000, '2027-01-15 17:00:00', 'POUSO', 3, 45),
       (109, 0, 'R2', 27000, '2027-01-15 19:00:00', 'SOBREVOO', NULL, NULL),
       (109, 1, 'R7', 27000, '2027-01-15 21:53:00', 'SOBREVOO', NULL, NULL),
       (109, 2, 'R5', 27000, '2027-01-15 23:05:00', 'POUSO', 3, 45);

-- As reservas abaixo correspondem aos slots calculados pela chegada (distância/velocidade,
-- arredondada para o minuto seguinte) e pelo período de permanência de 45 minutos.
INSERT INTO RESERVA (TIPO, PLANO_ID, SLOT, AEROVIA_ID, ALTITUDE, CODIGO_AEROPORTO, NUMERO_VAGA)
VALUES ('AEROVIA', 101, '2027-01-15 07:00:00', 'R1', 28000, NULL, NULL),
       ('ESTACIONAMENTO', 101, '2027-01-15 07:00:00', NULL, NULL, 'FLN', 1),
       ('ESTACIONAMENTO', 101, '2027-01-15 08:00:00', NULL, NULL, 'FLN', 1),

       ('AEROVIA', 102, '2027-01-15 09:00:00', 'R4', 28000, NULL, NULL),
       ('ESTACIONAMENTO', 102, '2027-01-15 09:00:00', NULL, NULL, 'CWB', 1),
       ('ESTACIONAMENTO', 102, '2027-01-15 10:00:00', NULL, NULL, 'CWB', 1),

       ('AEROVIA', 103, '2027-01-15 11:00:00', 'R5', 28000, NULL, NULL),
       ('ESTACIONAMENTO', 103, '2027-01-15 11:00:00', NULL, NULL, 'FLN', 2),
       ('ESTACIONAMENTO', 103, '2027-01-15 12:00:00', NULL, NULL, 'FLN', 2),

       ('AEROVIA', 104, '2027-01-15 13:00:00', 'R8', 28000, NULL, NULL),
       ('ESTACIONAMENTO', 104, '2027-01-15 13:00:00', NULL, NULL, 'POA', 1),
       ('ESTACIONAMENTO', 104, '2027-01-15 14:00:00', NULL, NULL, 'POA', 1),

       ('AEROVIA', 105, '2027-01-15 01:00:00', 'R2', 25000, NULL, NULL),
       ('AEROVIA', 105, '2027-01-15 02:00:00', 'R2', 25000, NULL, NULL),
       ('ESTACIONAMENTO', 105, '2027-01-15 02:00:00', NULL, NULL, 'GRU', 1),

       ('AEROVIA', 106, '2027-01-15 03:00:00', 'R3', 25000, NULL, NULL),
       ('AEROVIA', 106, '2027-01-15 04:00:00', 'R3', 25000, NULL, NULL),
       ('ESTACIONAMENTO', 106, '2027-01-15 04:00:00', NULL, NULL, 'POA', 2),

       ('AEROVIA', 107, '2027-01-16 08:00:00', 'R1', 29000, NULL, NULL),
       ('ESTACIONAMENTO', 107, '2027-01-16 08:00:00', NULL, NULL, 'FLN', 1),
       ('ESTACIONAMENTO', 107, '2027-01-16 09:00:00', NULL, NULL, 'FLN', 1);

-- Mantém os próximos IDs automáticos acima dos IDs fixos desta carga.
ALTER TABLE PLANO_DE_VOO ALTER COLUMN ID RESTART WITH 110;
