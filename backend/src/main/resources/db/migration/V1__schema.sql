-- =====================================================================
-- Plateforme de vote - Élection des membres du Bureau central
-- Schéma principal.
--
-- Secret du vote (cahier des charges §1 et §7) :
--   * L'identité de l'électeur (table voter : qui a voté) est stockée
--     SÉPARÉMENT du contenu des bulletins (table ballot : ce qui a été voté).
--   * La table ballot ne contient AUCUNE référence à l'électeur, AUCUN
--     horodatage, et son identifiant est un UUID aléatoire.
--   * Chaque bulletin (un par poste) est une ligne indépendante : les 13
--     choix d'un même électeur ne peuvent pas être regroupés.
-- =====================================================================

CREATE TABLE admin_user (
    id               BIGSERIAL PRIMARY KEY,
    username         VARCHAR(60)  NOT NULL UNIQUE,
    full_name        VARCHAR(120) NOT NULL,
    password_hash    VARCHAR(100) NOT NULL,
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_attempts  INT          NOT NULL DEFAULT 0,
    locked_until     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE voter (
    id          BIGSERIAL PRIMARY KEY,
    first_name  VARCHAR(120) NOT NULL,
    last_name   VARCHAR(120) NOT NULL,
    whatsapp    VARCHAR(20),
    email       VARCHAR(190),
    has_voted   BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT voter_contact_required CHECK (whatsapp IS NOT NULL OR email IS NOT NULL)
);
CREATE UNIQUE INDEX voter_whatsapp_uk ON voter (whatsapp) WHERE whatsapp IS NOT NULL;
CREATE UNIQUE INDEX voter_email_uk    ON voter (email)    WHERE email IS NOT NULL;

CREATE TABLE otp_challenge (
    id          BIGSERIAL PRIMARY KEY,
    voter_id    BIGINT       NOT NULL REFERENCES voter (id) ON DELETE CASCADE,
    code_hash   VARCHAR(100) NOT NULL,
    channel     VARCHAR(20)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    expires_at  TIMESTAMPTZ  NOT NULL,
    attempts    INT          NOT NULL DEFAULT 0,
    consumed    BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX otp_challenge_voter_idx ON otp_challenge (voter_id);

CREATE TABLE contest (
    id             BIGSERIAL PRIMARY KEY,
    title          VARCHAR(150) NOT NULL UNIQUE,
    sector         VARCHAR(100),
    display_order  INT          NOT NULL
);

CREATE TABLE candidate (
    id                  BIGSERIAL PRIMARY KEY,
    contest_id          BIGINT       NOT NULL REFERENCES contest (id),
    first_name          VARCHAR(120) NOT NULL,
    last_name           VARCHAR(120) NOT NULL,
    photo               BYTEA,
    photo_content_type  VARCHAR(50),
    photo_version       INT          NOT NULL DEFAULT 0
);
CREATE INDEX candidate_contest_idx ON candidate (contest_id);

-- Urne : un bulletin par poste et par électeur, sans lien avec l'électeur.
CREATE TABLE ballot (
    id            UUID        PRIMARY KEY,
    contest_id    BIGINT      NOT NULL REFERENCES contest (id),
    candidate_id  BIGINT      REFERENCES candidate (id),
    answer        VARCHAR(10),
    CONSTRAINT ballot_choice_xor CHECK (
        (candidate_id IS NOT NULL AND answer IS NULL) OR
        (candidate_id IS NULL AND answer IN ('POUR', 'CONTRE', 'NEUTRE'))
    )
);
CREATE INDEX ballot_contest_idx ON ballot (contest_id);

CREATE TABLE election_settings (
    id                 INT PRIMARY KEY CHECK (id = 1),
    title              VARCHAR(200) NOT NULL,
    opening_at         TIMESTAMPTZ,
    closing_at         TIMESTAMPTZ,
    closed_manually_at TIMESTAMPTZ,
    closed_by          VARCHAR(60),
    sealed_at          TIMESTAMPTZ,
    opening_logged_at  TIMESTAMPTZ
);

CREATE TABLE audit_log (
    id          BIGSERIAL PRIMARY KEY,
    at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actor       VARCHAR(60)  NOT NULL,
    action      VARCHAR(60)  NOT NULL,
    details     VARCHAR(2000),
    ip_address  VARCHAR(64)
);
CREATE INDEX audit_log_at_idx ON audit_log (at DESC);
