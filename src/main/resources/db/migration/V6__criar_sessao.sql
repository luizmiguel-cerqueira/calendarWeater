CREATE TABLE calendario.sessao (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    conta_id uuid NOT NULL REFERENCES calendario.conta(id) ON DELETE CASCADE,
    refresh_token_hash varchar(255) NOT NULL UNIQUE CHECK (refresh_token_hash <> ''),
    criado_em timestamptz NOT NULL DEFAULT now(),
    expira_em timestamptz NOT NULL CHECK (expira_em > criado_em),
    revogado_em timestamptz CHECK (revogado_em >= criado_em)
);
