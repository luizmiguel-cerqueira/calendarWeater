CREATE TABLE calendario.evento_permissao (
    evento_id uuid NOT NULL REFERENCES calendario.evento(id) ON DELETE CASCADE,
    conta_destinataria_id uuid NOT NULL REFERENCES calendario.conta(id) ON DELETE CASCADE,
    pode_editar boolean NOT NULL DEFAULT false,
    pode_excluir boolean NOT NULL DEFAULT false,
    pode_compartilhar boolean NOT NULL DEFAULT false,
    criado_em timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (evento_id, conta_destinataria_id)
);

COMMENT ON TABLE calendario.evento_permissao IS
    'Cada linha concede leitura somente à conta destinatária. Excluir a linha revoga o acesso.';
