-- =====================================================================
-- Inscription en ligne des électeurs (remplace l'import de la liste électorale).
--
--   * Chaque membre s'inscrit lui-même : prénom(s), nom, numéro WhatsApp, e-mail.
--   * L'inscription n'est valable qu'après confirmation par le code reçu par e-mail
--     (confirmed_at) : seuls les inscrits confirmés peuvent voter et sont comptés.
--   * Les inscrits forment la base de référence des membres : ils sont conservés.
--   * Aucun horodatage n'est ajouté au moment du vote (secret du vote).
-- =====================================================================

ALTER TABLE voter ADD COLUMN registered_at TIMESTAMPTZ;
ALTER TABLE voter ADD COLUMN confirmed_at  TIMESTAMPTZ;

-- Électeurs déjà présents (ajoutés par les administrateurs) : considérés comme confirmés.
UPDATE voter SET registered_at = now(), confirmed_at = now();

ALTER TABLE voter ALTER COLUMN registered_at SET NOT NULL;
ALTER TABLE voter ALTER COLUMN registered_at SET DEFAULT now();

CREATE INDEX voter_confirmed_idx ON voter (confirmed_at);

-- Les administrateurs peuvent fermer (puis rouvrir) les inscriptions.
ALTER TABLE election_settings ADD COLUMN registration_open BOOLEAN NOT NULL DEFAULT TRUE;
