CREATE TABLE calendario.localizacao (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    nome varchar(200) NOT NULL CHECK (btrim(nome) <> ''),
    cidade varchar(150),
    estado varchar(100),
    pais varchar(100),
    latitude numeric(9,6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude numeric(9,6) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    fuso_horario varchar(64) NOT NULL
);
