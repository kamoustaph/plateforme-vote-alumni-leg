-- =====================================================================
-- Annexe du cahier des charges : les 13 scrutins à paramétrer,
-- conformément à la liste officielle publiée par le communiqué n° 3
-- du 3 décembre 2026. Les photos sont ajoutées ensuite par les
-- administrateurs depuis l'interface.
-- Le type de bulletin est déduit du nombre de candidat(e)s :
--   1 candidat(e)    -> Pour / Contre / Neutre
--   plusieurs        -> un seul choix parmi les candidat(e)s
-- =====================================================================

INSERT INTO election_settings (id, title)
VALUES (1, 'Élection des membres du Bureau central');

INSERT INTO contest (title, sector, display_order) VALUES
 ('Président(e)',                                   NULL,         1),
 ('Vice-président(e) – Diaspora',                   'Diaspora',   2),
 ('Vice-président(e) – UGB',                        'UGB',        3),
 ('Vice-président(e) – UASZ',                       'UASZ',       4),
 ('Vice-président(e) – UN-CHK',                     'UN-CHK',     5),
 ('Vice-président(e) – UIDT',                       'UIDT',       6),
 ('Secrétaire général(e)',                          NULL,         7),
 ('Secrétaire général(e) adjoint(e)',               NULL,         8),
 ('Trésorier(ère)',                                 NULL,         9),
 ('Commissaire aux comptes',                        NULL,        10),
 ('Président(e) de la Commission sociale',          NULL,        11),
 ('Président(e) de la Commission pédagogique',      NULL,        12),
 ('Président(e) de la Commission des organisations', NULL,       13);

INSERT INTO candidate (contest_id, first_name, last_name)
SELECT c.id, v.first_name, v.last_name
FROM (VALUES
  ( 1, 1, 'Mamadou', 'DIOUF'),
  ( 2, 2, 'Cheikhouna', 'KA'),
  ( 3, 3, 'Awa', 'DIOUF'),
  ( 4, 4, 'Moustapha', 'DIAGNE'),
  ( 5, 5, 'Fallou Mbaye', 'NIANG'),
  ( 6, 6, 'Yacine', 'SARR'),
  ( 7, 7, 'Adama Mbagnick', 'NDOUR'),
  ( 8, 7, 'Elhadji Diarga', 'DIOP'),
  ( 9, 7, 'Samba', 'DIOUF'),
  (10, 8, 'Elimane Mamadou', 'LY'),
  (11, 8, 'Khady', 'DIAGNE'),
  (12, 8, 'Mame Diarra', 'FAYE'),
  (13, 9, 'Fallou', 'NDIAYE'),
  (14, 9, 'Maleye', 'GUEYE'),
  (15, 9, 'Kainack', 'TINE'),
  (16, 10, 'Lamine', 'NIANG'),
  (17, 11, 'Fatou', 'FAYE'),
  (18, 12, 'Massila', 'DIOUCK'),
  (19, 12, 'Ibrahima', 'GNANG'),
  (20, 12, 'Aliou', 'FALL'),
  (21, 13, 'Nogaye', 'FALL')
) AS v(ord, display_order, first_name, last_name)
JOIN contest c ON c.display_order = v.display_order
ORDER BY v.ord;
