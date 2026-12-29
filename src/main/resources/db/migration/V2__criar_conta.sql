CREATE TABLE calendario.conta (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    nome varchar(150) NOT NULL CHECK (btrim(nome) <> ''),
    email varchar(255) NOT NULL CHECK (btrim(email) <> ''),
    senha_hash varchar(255) NOT NULL CHECK (senha_hash <> ''),
    fuso_horario varchar(64) NOT NULL DEFAULT 'America/Sao_Paulo',
    ativo boolean NOT NULL DEFAULT true,
    criado_em timestamptz NOT NULL DEFAULT now(),
    atualizado_em timestamptz NOT NULL DEFAULT now(),
    UNIQUE (id, fuso_horario)
);

CREATE UNIQUE INDEX conta_email_unico ON calendario.conta (lower(btrim(email)));
CREATE TRIGGER atualizar_conta BEFORE UPDATE ON calendario.conta
FOR EACH ROW EXECUTE FUNCTION calendario.marcar_atualizacao();
