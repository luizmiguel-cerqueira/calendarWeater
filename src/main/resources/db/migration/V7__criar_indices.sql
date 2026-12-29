CREATE INDEX evento_conta_inicio ON calendario.evento (conta_id, inicio);
CREATE INDEX evento_conta_data ON calendario.evento (conta_id, data_dia_inteiro)
    WHERE data_dia_inteiro IS NOT NULL;
CREATE INDEX permissao_destinataria ON calendario.evento_permissao (conta_destinataria_id, evento_id);
CREATE INDEX sessao_conta ON calendario.sessao (conta_id);
CREATE INDEX sessao_expiracao ON calendario.sessao (expira_em);
