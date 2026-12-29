CREATE TABLE calendario.evento (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    conta_id uuid NOT NULL REFERENCES calendario.conta(id),
    localizacao_id uuid REFERENCES calendario.localizacao(id),
    titulo varchar(200) NOT NULL CHECK (btrim(titulo) <> ''),
    descricao text,
    inicio timestamptz,
    fim timestamptz,
    fuso_horario varchar(64),
    data_dia_inteiro date,
    bloqueia_dia boolean,
    cor varchar(7) CHECK (cor ~ '^#[0-9a-fA-F]{6}$'),
    criado_em timestamptz NOT NULL DEFAULT now(),
    atualizado_em timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT formato_evento CHECK (
        (inicio IS NOT NULL AND fim IS NOT NULL AND fim > inicio
         AND fuso_horario IS NOT NULL AND data_dia_inteiro IS NULL AND bloqueia_dia IS NULL)
        OR (inicio IS NULL AND fim IS NULL AND fuso_horario IS NULL
            AND data_dia_inteiro IS NOT NULL AND bloqueia_dia IS NOT NULL)
    ),

    -- A FK mantém o fuso do bloqueio sincronizado sem mudar a data ou os eventos com hora.
    fuso_bloqueio varchar(64),
    FOREIGN KEY (conta_id, fuso_bloqueio)
        REFERENCES calendario.conta(id, fuso_horario) ON UPDATE CASCADE,
    CONSTRAINT fuso_do_bloqueio CHECK ((bloqueia_dia IS TRUE) = (fuso_bloqueio IS NOT NULL)),
    reserva tstzrange GENERATED ALWAYS AS (
        CASE
            WHEN inicio IS NOT NULL THEN tstzrange(inicio, fim, '[)')
            WHEN bloqueia_dia THEN tstzrange(
                data_dia_inteiro::timestamp AT TIME ZONE fuso_bloqueio,
                (data_dia_inteiro + 1)::timestamp AT TIME ZONE fuso_bloqueio, '[)')
        END
    ) STORED,
    CONSTRAINT evento_sem_conflito EXCLUDE USING gist (conta_id WITH =, reserva WITH &&)
        WHERE (reserva IS NOT NULL) DEFERRABLE INITIALLY IMMEDIATE
);

CREATE FUNCTION calendario.definir_fuso_bloqueio() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.bloqueia_dia THEN
        SELECT fuso_horario INTO NEW.fuso_bloqueio
        FROM calendario.conta WHERE id = NEW.conta_id;
    ELSE
        NEW.fuso_bloqueio := NULL;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER definir_fuso BEFORE INSERT OR UPDATE OF conta_id, bloqueia_dia
ON calendario.evento FOR EACH ROW EXECUTE FUNCTION calendario.definir_fuso_bloqueio();
CREATE TRIGGER atualizar_evento BEFORE UPDATE ON calendario.evento
FOR EACH ROW EXECUTE FUNCTION calendario.marcar_atualizacao();
