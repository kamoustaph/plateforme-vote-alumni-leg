"""Guide des administrateurs (membres du Pôle candidatures), PDF A4 aux couleurs du Réseau.

Usage : python3 docs/generer_guide_admin.py
"""
import os
from pathlib import Path

from reportlab.lib.colors import HexColor, white
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (CondPageBreak, Image, KeepTogether, PageBreak, Paragraph,
                                SimpleDocTemplate, Spacer, Table, TableStyle)

ROOT = Path(__file__).resolve().parent.parent
# Captures d'écran du vote d'essai (dossier docs/captures, ou GUIDE_CAPTURES=...)
IMG = Path(os.environ.get("GUIDE_CAPTURES", ROOT / "docs" / "captures"))
URL = "https://vote.alumni-leg-diourbel.org"
NAVY, BLUE, RED, GREEN, SKY = (HexColor(c) for c in ("#002060", "#012c82", "#d01018", "#007038", "#e8f1f8"))
MUTED, LINE, YELLOW_BG = HexColor("#5b6785"), HexColor("#d8e1ee"), HexColor("#fff8d6")

F = "/usr/share/fonts/truetype/dejavu/"
pdfmetrics.registerFont(TTFont("Sans", F + "DejaVuSans.ttf"))
pdfmetrics.registerFont(TTFont("Sans-Bold", F + "DejaVuSans-Bold.ttf"))
pdfmetrics.registerFont(TTFont("Sans-It", F + "DejaVuSans-Oblique.ttf"))
pdfmetrics.registerFont(TTFont("Serif-Bold", F + "DejaVuSerif-Bold.ttf"))
pdfmetrics.registerFont(TTFont("Serif-It", F + "DejaVuSerif-Italic.ttf"))
pdfmetrics.registerFontFamily("Sans", normal="Sans", bold="Sans-Bold", italic="Sans-It", boldItalic="Sans-Bold")

body = ParagraphStyle("body", fontName="Sans", fontSize=9.6, leading=13.6, spaceAfter=4)
small = ParagraphStyle("small", parent=body, fontSize=8.2, leading=11, textColor=MUTED)
caption = ParagraphStyle("cap", parent=small, alignment=1, spaceBefore=2, spaceAfter=8)
bullet = ParagraphStyle("bul", parent=body, leftIndent=12, bulletIndent=2, spaceAfter=2)
h1 = ParagraphStyle("h1", fontName="Serif-Bold", fontSize=15, leading=19, textColor=NAVY, spaceBefore=12, spaceAfter=6)
h2 = ParagraphStyle("h2", fontName="Sans-Bold", fontSize=10.8, leading=14, textColor=BLUE, spaceBefore=8, spaceAfter=3)
title = ParagraphStyle("title", fontName="Serif-Bold", fontSize=22, leading=27, textColor=NAVY, alignment=1)
subtitle = ParagraphStyle("sub", fontName="Serif-It", fontSize=11, leading=15, textColor=MUTED, alignment=1)
pole = ParagraphStyle("pole", fontName="Serif-Bold", fontSize=9, textColor=BLUE, alignment=1, spaceAfter=6)
cell = ParagraphStyle("cell", parent=body, fontSize=8.8, leading=12, spaceAfter=0)
cellb = ParagraphStyle("cellb", parent=cell, fontName="Sans-Bold", textColor=NAVY)
cellw = ParagraphStyle("cellw", parent=cell, fontName="Sans-Bold", textColor=white)


def P(t, s=body):
    return Paragraph(t, s)


def bullets(items):
    return [Paragraph(i, bullet, bulletText="•") for i in items]


def steps(items):
    return [Paragraph(i, bullet, bulletText=f"{n}.") for n, i in enumerate(items, 1)]


def box(content, bg=SKY, border=NAVY):
    flow = [P(c) if isinstance(c, str) else c for c in (content if isinstance(content, list) else [content])]
    t = Table([[flow]], colWidths=[None])
    t.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, -1), bg), ("LINEBEFORE", (0, 0), (0, -1), 3, border),
                           ("LEFTPADDING", (0, 0), (-1, -1), 9), ("RIGHTPADDING", (0, 0), (-1, -1), 9),
                           ("TOPPADDING", (0, 0), (-1, -1), 6), ("BOTTOMPADDING", (0, 0), (-1, -1), 4)]))
    return t


def table(rows, widths, header=True):
    data = [[P(c, cellw if (header and r == 0) else (cellb if c_i == 0 else cell)) for c_i, c in enumerate(row)]
            for r, row in enumerate(rows)]
    t = Table(data, colWidths=widths, repeatRows=1 if header else 0)
    st = [("VALIGN", (0, 0), (-1, -1), "TOP"), ("GRID", (0, 0), (-1, -1), 0.5, LINE),
          ("TOPPADDING", (0, 0), (-1, -1), 4), ("BOTTOMPADDING", (0, 0), (-1, -1), 4)]
    if header:
        st.append(("BACKGROUND", (0, 0), (-1, 0), NAVY))
    t.setStyle(TableStyle(st))
    return t


def shot(name, width_mm, cap, keep=True):
    path = IMG / name
    from PIL import Image as PI
    w, h = PI.open(path).size
    img = Image(str(path), width=width_mm * mm, height=width_mm * mm * h / w)
    frame = Table([[img]], colWidths=[width_mm * mm + 2])
    frame.setStyle(TableStyle([("BOX", (0, 0), (-1, -1), 0.6, LINE), ("LEFTPADDING", (0, 0), (-1, -1), 1),
                               ("RIGHTPADDING", (0, 0), (-1, -1), 1), ("TOPPADDING", (0, 0), (-1, -1), 1),
                               ("BOTTOMPADDING", (0, 0), (-1, -1), 1)]))
    parts = [frame, P(cap, caption)]
    return KeepTogether(parts) if keep else parts


def decor(canvas, doc):
    canvas.saveState()
    w, h = A4
    canvas.drawImage(str(ROOT / "frontend/public/logo.jpg"), 18 * mm, h - 19 * mm, 11 * mm, 11 * mm, mask="auto")
    canvas.setFont("Serif-Bold", 9)
    canvas.setFillColor(NAVY)
    canvas.drawString(32 * mm, h - 13 * mm, "RÉSEAU DES ALUMNI DU LEG")
    canvas.setFont("Sans", 7.5)
    canvas.setFillColor(MUTED)
    canvas.drawString(32 * mm, h - 17 * mm, "Comité électoral — Guide des administrateurs")
    canvas.setStrokeColor(RED)
    canvas.setLineWidth(1.4)
    canvas.line(18 * mm, h - 21 * mm, w - 18 * mm, h - 21 * mm)
    canvas.setFont("Sans", 7.5)
    canvas.drawString(18 * mm, 10 * mm, "Document interne au Pôle candidatures — ne pas diffuser")
    canvas.drawRightString(w - 18 * mm, 10 * mm, f"Page {doc.page}")
    canvas.restoreState()


s = []
# ------------------------------------------------------------------ Couverture
s += [Spacer(1, 2 * mm), Image(str(ROOT / "frontend/public/logo.jpg"), 28 * mm, 28 * mm), Spacer(1, 2 * mm),
      P("P Ô L E &nbsp; C A N D I D A T U R E S", pole),
      P("Guide des administrateurs", title),
      P("Plateforme de vote — Élection des membres du Bureau central", subtitle), Spacer(1, 6 * mm)]
s.append(box([
    f"<b>Adresse de l'espace administrateurs :</b> <font color='#012c82'>{URL}/admin/connexion</font>",
    f"<b>Page des électeurs :</b> <font color='#012c82'>{URL}</font>",
    f"<b>Lien d'inscription à diffuser aux membres :</b> <font color='#012c82'>{URL}/inscription</font>",
    "<b>Vos identifiants :</b> transmis personnellement. Chaque membre a son propre compte : "
    "ne le prêtez jamais, toutes les actions sont enregistrées à votre nom.",
]))
s.append(Spacer(1, 4 * mm))
s.append(P("Les 5 règles d'or", h2))
s.append(table([
    ["Règle", "Ce que cela veut dire pour vous"],
    ["Un électeur, un vote", "Chaque électeur vote une seule fois et ne peut plus modifier son vote. Personne, "
     "même un administrateur, ne peut l'annuler ni le refaire."],
    ["Secret du vote", "La plateforme sait <i>qui</i> a voté, jamais <i>pour qui</i>. Aucun écran ne permet de "
     "relier un électeur à ses choix."],
    ["Aucun résultat avant la clôture", "Pendant le vote, vous ne voyez que le nombre de votants et le taux de "
     "participation. Les résultats n'existent qu'après la clôture."],
    ["Inscription obligatoire", "Chaque membre s'inscrit lui-même en ligne et confirme son adresse e-mail par "
     "un code. Sans inscription confirmée, pas de vote."],
    ["Tout est tracé", "Connexions, inscriptions, modifications, programmation, clôture, exports : tout est "
     "enregistré dans le <b>Journal</b>, avec le nom de l'administrateur."],
], [44 * mm, None]))
s.append(Spacer(1, 3 * mm))
s.append(P("Sommaire", h2))
s += steps(["Se connecter et sécuriser son compte", "Le menu", "Préparer les candidat(e)s et les photos",
            "Les inscriptions des membres", "Programmer, suivre et clôturer le scrutin",
            "Résultats et exports", "Journal et comptes", "Vote d'essai et remise à zéro",
            "Ce que voit l'électeur", "Répondre aux questions des électeurs", "Règles de sécurité et contact"])
s.append(PageBreak())

# ------------------------------------------------------------------ 1. Connexion
s.append(P("1. Se connecter et sécuriser son compte", h1))
s += steps([
    f"Ouvrez <b>{URL}/admin/connexion</b> sur un ordinateur (conseillé) ou un téléphone.",
    "Saisissez votre <b>identifiant</b> et votre <b>mot de passe</b>, puis « Se connecter ».",
    "<b>À la première connexion</b> : menu <b>Comptes</b> → « Changer mon mot de passe ». Choisissez au moins "
    "10 caractères avec des lettres et des chiffres, connu de vous seul.",
    "En fin de séance, cliquez sur <b>Se déconnecter</b> (en haut à droite), surtout sur un ordinateur partagé.",
])
s.append(box([
    "<b>Bon à savoir.</b> Après 5 mots de passe erronés, le compte est bloqué 15 minutes. "
    "La session se ferme d'elle-même au bout de 4 heures : il suffit de se reconnecter. "
    "En cas d'oubli, un autre membre peut vous attribuer un nouveau mot de passe (menu Comptes)."], YELLOW_BG, HexColor("#d4a800")))

# ------------------------------------------------------------------ 2. Menu
s.append(P("2. Le menu", h1))
s.append(table([
    ["Rubrique", "À quoi elle sert"],
    ["Tableau de bord", "État du scrutin, participation en temps réel, ouverture ou fermeture des inscriptions, "
     "programmation de l'ouverture et de la clôture, clôture manuelle, contrôles de paramétrage, remise à zéro."],
    ["Candidat(e)s", "Les 13 postes de l'annexe et leurs candidat(e)s : noms, photos, ajout ou retrait."],
    ["Inscrits", "Base de tous les membres inscrits (base de référence) : filtres, recherche, correction, "
     "suppression d'un doublon, export en tableur, lien d'inscription à diffuser."],
    ["Résultats", "Dépouillement après la clôture, liste des élu(e)s, téléchargement PDF et tableur."],
    ["Journal", "Historique paginé de toutes les actions (administrateurs et inscriptions), avec filtres."],
    ["Comptes", "Comptes des membres du Pôle, changement de votre mot de passe."],
], [36 * mm, None]))
s.append(Spacer(1, 3 * mm))
s.append(P("Les quatre états du scrutin, affichés en haut à droite du Tableau de bord :", body))
s.append(table([
    ["État", "Signification", "Ce qui est possible"],
    ["En préparation", "Aucune date programmée.", "Tout modifier : candidat(e)s, photos, corrections "
     "d'inscriptions. Les membres s'inscrivent."],
    ["Ouverture programmée", "Dates fixées, vote pas encore ouvert.",
     "Les membres continuent de s'inscrire. Modifier noms et photos. Pour ajouter ou retirer un(e) candidat(e) : "
     "annuler d'abord la programmation."],
    ["Vote ouvert", "Les inscrits votent.", "Suivre la participation, fermer les inscriptions si besoin, clôturer "
     "manuellement. Les nouveaux inscrits peuvent voter aussitôt. <b>Plus de modification</b> des candidat(e)s "
     "ni des inscriptions."],
    ["Scrutin clos", "Vote et inscriptions terminés.", "Consulter et exporter les résultats. Remise à zéro "
     "(essais uniquement)."],
], [36 * mm, 48 * mm, None]))

# ------------------------------------------------------------------ 3. Candidats
s.append(P("3. Préparer les candidat(e)s et les photos", h1))
s.append(P("Les 13 postes et les 21 candidat(e)s du communiqué n° 3 sont déjà saisis. Un poste avec un seul "
           "candidat donne un bulletin <b>Pour / Contre / Neutre</b> ; un poste avec plusieurs candidat(e)s donne "
           "un bulletin à <b>choix unique</b>. Le type de bulletin s'ajuste tout seul."))
s += bullets([
    "<b>Ajouter une photo</b> : bouton « Ajouter une photo » à côté du nom, puis choisir le fichier. "
    "La plateforme recadre automatiquement l'image en carré et l'allège (moins de 300 Ko).",
    "<b>Photos conseillées</b> : de face, visage centré, fond uni, même cadrage pour tous.",
    "<b>Corriger un nom</b> : « Modifier », puis « Enregistrer ». <b>Retirer</b> : « Retirer » (avec confirmation).",
    "<b>Ajouter un(e) candidat(e)</b> : champs « Prénom(s) » et « Nom » sous le poste, puis « + Ajouter ».",
])
s.append(box("Tant qu'une photo manque, le Tableau de bord l'indique dans « Points d'attention ». "
             "Ce n'est pas bloquant, mais toutes les photos devraient être en place avant la validation par le "
             "Comité électoral."))

# ------------------------------------------------------------------ 4. Inscriptions
s.append(P("4. Les inscriptions des membres", h1))
s.append(P("Il n'y a plus de liste électorale à importer : <b>chaque membre s'inscrit lui-même</b> sur la plateforme, "
           "avant ou pendant le vote. L'inscription est obligatoire pour voter. Les inscrits sont conservés : ils "
           "forment la <b>base de référence des membres</b> du Réseau."))
s.append(P("Comment un membre s'inscrit", h2))
s += steps([
    f"Il ouvre <b>{URL}/inscription</b> (ou le bouton « S'inscrire » de l'accueil).",
    "Il saisit <b>prénom(s), nom, numéro WhatsApp et adresse e-mail</b> (les quatre sont obligatoires) et certifie "
    "être membre du Réseau.",
    "Il reçoit un <b>code de confirmation</b> par e-mail et le saisit : l'inscription est alors <b>confirmée</b>.",
    "Si le vote est ouvert, il est dirigé <b>directement vers ses bulletins</b>. Sinon, la page lui indique la date "
    "d'ouverture et le bouton « Voter » s'activera à l'heure dite.",
])
row = Table([[shot("inscription.jpg", 50, "Formulaire d'inscription", False),
              shot("inscrit-ok.jpg", 50, "Inscription confirmée (avant l'ouverture)", False)]],
            colWidths=[58 * mm] * 2, hAlign="CENTER")
row.setStyle(TableStyle([("VALIGN", (0, 0), (-1, -1), "TOP")]))
s.append(row)
s.append(P("Règles appliquées automatiquement", h2))
s += bullets([
    "<b>Un membre, une inscription</b> : une adresse e-mail ou un numéro WhatsApp déjà confirmé ne peut pas servir "
    "une seconde fois (« Vous êtes déjà inscrit(e) »).",
    "Une inscription <b>non confirmée</b> (code jamais saisi) reste « En attente » : la personne ne peut pas voter et "
    "n'est pas comptée. Elle peut recommencer l'inscription pour recevoir un nouveau code.",
    "Numéros sénégalais : 9 chiffres suffisent (+221 est ajouté). <b>Diaspora : le + et l'indicatif</b> (+33…, +1…).",
])
s.append(P("La page « Inscrits »", h2))
s += bullets([
    "Compteurs : inscrits confirmés, en attente de confirmation, ont voté.",
    "<b>Lien d'inscription</b> avec un bouton « Copier » : à partager sur les groupes WhatsApp du Réseau.",
    "Filtres (Tous, Confirmés, En attente, Ont voté, N'ont pas encore voté), recherche, tri, 25 à 100 lignes par "
    "page, pagination.",
    "« <b>Corriger</b> » une faute de frappe signalée par le membre (avant l'ouverture). Si l'adresse e-mail change, "
    "le membre doit confirmer de nouveau.",
    "« <b>Supprimer</b> » un doublon ou une personne qui n'est pas membre (jamais quelqu'un qui a voté). "
    "Vérifiez avant : l'action est journalisée.",
    "« <b>Exporter la base (.xlsx)</b> » : la base de référence complète, à conserver par le Pôle.",
])
s.append(shot("inscrits.jpg", 165, "Page Inscrits (exemple du vote d'essai)."))
s.append(P("Fermer les inscriptions", h2))
s.append(P("Dans le Tableau de bord, cadre « <b>Inscriptions en ligne</b> » : « Fermer les inscriptions » (sur décision "
           "du Pôle, par exemple à l'ouverture du vote). Les inscrits confirmés peuvent toujours voter ; les "
           "inscriptions en attente ne peuvent plus être confirmées. Vous pouvez les rouvrir. À la clôture du "
           "scrutin, les inscriptions se terminent automatiquement."))
s.append(box("Les numéros et adresses des inscrits sont confidentiels : ils ne servent qu'au vote et à la base "
             "des membres. Ne les diffusez pas.", YELLOW_BG, HexColor("#d4a800")))

# ------------------------------------------------------------------ 5. Programmer
s.append(CondPageBreak(70 * mm))
s.append(P("5. Programmer, suivre et clôturer le scrutin", h1))
s.append(P("Avant de programmer", h2))
s.append(P("Le cadre « <b>Contrôles de paramétrage</b> » du Tableau de bord doit afficher « Paramétrage complet ». "
           "Les erreurs en rouge (poste sans candidat) empêchent de programmer. Il n'est pas nécessaire d'attendre "
           "les inscriptions : les membres peuvent s'inscrire jusqu'à la clôture. "
           "Faites ensuite valider le paramétrage par le <b>Comité électoral</b>."))
s.append(P("Programmer", h2))
s += steps([
    "Tableau de bord → cadre « Ouverture et clôture ».",
    "Saisissez la date et l'heure d'<b>ouverture</b> et de <b>clôture</b>, en <b>heure de Dakar</b>.",
    "« <b>Programmer le scrutin</b> » : une boîte de dialogue récapitule les dates ; « Programmer » pour confirmer. "
    "L'ouverture et la clôture se feront <b>automatiquement</b> à l'heure dite.",
    "Pour changer les dates avant l'ouverture : modifier puis reprogrammer, ou « Annuler la programmation ».",
])
s.append(P("Pendant le vote", h2))
s.append(P("Le Tableau de bord s'actualise toutes les 10 secondes : nombre de <b>votants</b>, <b>inscrits confirmés</b>, "
           "<b>taux de participation</b> (calculé sur les inscrits confirmés) et inscriptions en attente. "
           "Aucun résultat n'est calculé avant la clôture."))
s.append(shot("dashboard.jpg", 150, "Tableau de bord pendant un scrutin ouvert (exemple issu du vote d'essai)."))
s.append(P("Clôture manuelle (exceptionnelle)", h2))
s.append(P("Le bouton « <b>Clôturer maintenant…</b> » ouvre une boîte de dialogue : saisissez <b>CLOTURER</b> puis "
           "« Clôturer définitivement ». Le vote s'arrête immédiatement. Cette action est <b>définitive</b> et "
           "journalisée : à n'utiliser que sur décision du Comité électoral. Sinon, laissez la clôture automatique "
           "se faire."))

# ------------------------------------------------------------------ 6. Résultats
s.append(CondPageBreak(60 * mm))
s.append(P("6. Résultats et exports", h1))
s.append(P("Dès la clôture, la plateforme calcule les résultats. Menu <b>Résultats</b> :"))
s += bullets([
    "<b>Synthèse</b> : inscrits, votants, participation, nombre de bulletins et contrôle « <b>Conforme</b> » "
    "(autant de bulletins par poste que de votants).",
    "<b>Liste récapitulative des élu(e)s</b>, puis le <b>détail par poste</b> (voix et pourcentages).",
    "<b>Télécharger le PDF</b> : document officiel avec le logo, à remettre au Comité électoral.",
    "<b>Télécharger le tableur</b> : 4 onglets, dont « Bulletins anonymes », qui permet un recomptage "
    "indépendant sans connaître les votants.",
    "<b>Recompter</b> : refait le calcul à partir des bulletins ; le résultat doit être identique.",
])
s.append(P("Règles de décompte (§ 6 du cahier des charges)", h2))
s.append(table([
    ["Type de poste", "Règle appliquée automatiquement"],
    ["Candidat(e) unique", "Élu(e) si les votes <b>Pour</b> sont <b>strictement supérieurs</b> aux votes "
     "<b>Contre</b>. Les votes Neutre sont comptés et affichés mais n'entrent pas dans la décision."],
    ["Plusieurs candidat(e)s", "Est élu(e) celui ou celle qui a le plus de voix. En cas d'<b>égalité</b>, la "
     "plateforme l'affiche en jaune : <b>le Comité électoral tranche</b>."],
], [38 * mm, None]))
s.append(Spacer(1, 3 * mm))
s.append(shot("resultats.jpg", 140, "Page Résultats après clôture (exemple du vote d'essai, avec une égalité signalée)."))
s.append(box("Les pourcentages sont calculés sur le nombre de votants du poste. Ne communiquez aucun résultat "
             "avant la proclamation officielle par le Comité électoral."))

# ------------------------------------------------------------------ 7. Journal & comptes
s.append(CondPageBreak(70 * mm))
s.append(P("7. Journal et comptes", h1))
s.append(P("Le <b>Journal</b> liste toutes les actions avec la date, l'heure (Dakar), l'auteur et le détail : "
           "connexions et échecs de connexion, inscriptions confirmées, ouverture ou fermeture des inscriptions, "
           "correction ou suppression d'un inscrit, modification d'un candidat ou d'une photo, programmation, "
           "ouverture et clôture, exports, remise à zéro. Il ne contient jamais le contenu des votes et ne peut pas "
           "être effacé."))
s += bullets([
    "Il est <b>paginé</b> (25, 50 ou 100 lignes par page) : les numéros en bas permettent de remonter dans l'historique.",
    "Le menu « <b>Toutes les actions</b> » filtre par type (ex. « Inscription confirmée », « Connexion »), et la "
    "recherche trouve un nom, un identifiant ou une adresse IP. « Tout afficher » retire les filtres.",
])
s.append(shot("journal.jpg", 165, "Journal des actions (exemple du vote d'essai)."))
s.append(P("Dans <b>Comptes</b>, chaque membre peut créer un compte pour un nouveau membre du Pôle, désactiver un "
           "compte (le membre perd l'accès immédiatement), attribuer un nouveau mot de passe ou changer le sien. "
           "Tous les comptes ont les mêmes droits : agissez toujours en accord avec le Pôle."))

# ------------------------------------------------------------------ 8. Essai
s.append(P("8. Vote d'essai et remise à zéro", h1))
s.append(P("Le cahier des charges impose un vote d'essai avant l'ouverture réelle. Procédure :"))
s += steps([
    f"Inscrivez 2 ou 3 <b>faux électeurs</b> sur <b>{URL}/inscription</b>, avec des adresses e-mail auxquelles "
    "vous avez accès (une inscription avant l'ouverture, une pendant le vote).",
    "Programmez un scrutin court (ouverture maintenant, clôture dans une heure).",
    f"Votez depuis un téléphone sur <b>{URL}</b> avec ces adresses, en testant les deux types de bulletins.",
    "Vérifiez le Tableau de bord, clôturez, contrôlez les résultats, le PDF, le tableur et le Journal.",
    "Faites la <b>remise à zéro</b>.",
])
s.append(P("Remise à zéro", h2))
s.append(P("En bas du Tableau de bord, quand le vote n'est pas ouvert : « Remettre la plateforme à zéro… ». Dans la "
           "boîte de dialogue, cochez « <b>Supprimer aussi tous les inscrits</b> » pour effacer les inscriptions de "
           "l'essai, saisissez exactement <b>REMISE A ZERO</b>, puis validez. Les bulletins, les codes, les "
           "émargements et la programmation sont effacés et les inscriptions sont rouvertes. Les postes, les "
           "candidat(e)s, les photos, les comptes et le Journal sont conservés."))
s.append(box("<b>Si de vrais membres se sont déjà inscrits</b>, ne cochez pas « Supprimer aussi tous les inscrits » : "
             "supprimez plutôt les faux électeurs un par un dans la page Inscrits. "
             "<b>Ne jamais faire de remise à zéro après le vrai scrutin</b> : elle effacerait les bulletins. "
             "Téléchargez toujours le PDF et le tableur des résultats juste après la clôture.",
             HexColor("#fdecec"), RED))

# ------------------------------------------------------------------ 9. Électeur
s.append(CondPageBreak(90 * mm))
s.append(P("9. Ce que voit l'électeur", h1))
s.append(P("Connaître le parcours de l'électeur vous aidera à répondre à ses questions."))
s += steps([
    f"Il ouvre <b>{URL}</b> : logo, consignes, dates et heures, compte à rebours avant l'ouverture, boutons "
    "« S'inscrire » et « Voter » (actif seulement pendant le vote).",
    "S'il n'est pas inscrit, il s'inscrit (voir partie 4). Inscrit pendant le vote, il arrive directement sur ses "
    "bulletins.",
    "Sinon, « Voter » : il saisit l'<b>adresse e-mail de son inscription</b> et reçoit un <b>code à 6 chiffres</b>, "
    "valable 10 minutes.",
    "Il vote pour les <b>13 postes</b>, un bulletin par écran, avec la photo, le prénom, le nom et le poste de "
    "chaque candidat(e).",
    "Un <b>récapitulatif</b> lui permet de corriger ses choix, puis il valide définitivement dans une boîte de "
    "dialogue de confirmation.",
    "Un message confirme que son vote est enregistré, sans en révéler le contenu.",
])
row = Table([[shot("bulletin1.jpg", 38, "Candidat(e) unique", False),
              shot("bulletin2.jpg", 38, "Plusieurs candidat(e)s", False),
              shot("recap.jpg", 38, "Récapitulatif", False), shot("confirm.jpg", 38, "Confirmation", False)]],
            colWidths=[42 * mm] * 4)
row.setStyle(TableStyle([("VALIGN", (0, 0), (-1, -1), "TOP"), ("LEFTPADDING", (0, 0), (-1, -1), 1)]))
s.append(Spacer(1, 2 * mm))
s.append(row)
s.append(P("Une notice pour les électeurs (<i>notice-electeurs.pdf</i>) est à diffuser avec le communiqué "
           "annonçant le vote.", small))

# ------------------------------------------------------------------ 10. FAQ
s.append(P("10. Répondre aux questions des électeurs", h1))
s.append(table([
    ["Situation", "Réponse à donner"],
    ["« Comment je m'inscris ? »", f"Lui envoyer le lien <b>{URL}/inscription</b>. Il faut une adresse e-mail "
     "qu'il consulte : le code de confirmation y est envoyé."],
    ["« Je n'ai pas reçu mon code. »", "Regarder dans les <b>Spams</b> et <b>Promotions</b>, attendre une minute "
     "puis « Renvoyer le code ». Vérifier dans la page Inscrits que son adresse e-mail est la bonne : il doit "
     "saisir exactement celle-ci."],
    ["« On me dit que je suis déjà inscrit. »", "Son adresse (ou son numéro) a déjà une inscription confirmée : il "
     "n'a rien à refaire, il clique sur « Voter » à l'ouverture. Si quelqu'un d'autre a utilisé son numéro, "
     "vérifier dans Inscrits et supprimer l'inscription frauduleuse (sur décision du Pôle)."],
    ["« Mon code ne marche pas. »", "Le code expire après 10 minutes et sert une seule fois. Après 5 erreurs, il "
     "faut en demander un nouveau. Toujours utiliser le <b>dernier</b> code reçu."],
    ["« Mon inscription est en attente » ou « mon adresse a changé ».", "En attente : il n'a pas saisi le code ; "
     "il refait l'inscription pour en recevoir un nouveau. Adresse erronée : la corriger dans Inscrits "
     "(« Corriger ») avant l'ouverture, puis il confirme avec le code reçu. <b>Pendant le vote, les corrections "
     "sont verrouillées</b> : transmettre au Comité électoral."],
    ["« Je me suis trompé, je veux revoter. »", "Impossible : après validation, le vote est définitif (règle « un "
     "électeur, un vote »). Le récapitulatif permettait de corriger avant l'envoi."],
    ["« On me dit que j'ai déjà voté. »", "Son vote est bien enregistré. S'il affirme ne pas avoir voté, prévenir "
     "le Comité électoral ; personne ne peut voir pour qui il a voté."],
    ["« Ma session a expiré. »", "Au-delà de 30 minutes, il faut se réidentifier ; le vote n'avait pas été "
     "envoyé, il recommence simplement."],
    ["« Pouvez-vous me dire pour qui j'ai voté ? »", "Non : la plateforme ne le sait pas (secret du vote)."],
], [50 * mm, None]))

# ------------------------------------------------------------------ 11. Sécurité
s.append(P("11. Règles de sécurité et contact", h1))
s += bullets([
    "Ne communiquez <b>jamais</b> votre mot de passe, même à un autre membre du Pôle ; ne vous connectez pas avec "
    "le compte d'un autre.",
    "Ne demandez jamais à un électeur de vous donner son code de vote.",
    "Les contacts des inscrits ne servent qu'au vote et à la base des membres : ni diffusion, ni capture d'écran. "
    "L'export de la base est à conserver en lieu sûr.",
    "Aucune information sur les résultats avant la proclamation officielle.",
    "Déconnectez-vous après chaque séance ; signalez tout comportement anormal (connexion inconnue dans le Journal).",
    "Toute action sensible (clôture manuelle, remise à zéro, retrait d'un candidat) se fait sur décision du Pôle "
    "ou du Comité électoral.",
])
s.append(Spacer(1, 3 * mm))
s.append(box("<b>Problème technique</b> (site inaccessible, codes non reçus pour plusieurs électeurs, "
             "message d'erreur) : contactez le responsable technique de la plateforme, Moustapha Ka, en précisant "
             "l'heure, l'écran concerné et le message affiché (une capture d'écran aide)."))

out = ROOT / "docs" / "guide-administrateurs.pdf"
doc = SimpleDocTemplate(str(out), pagesize=A4, leftMargin=18 * mm, rightMargin=18 * mm,
                        topMargin=27 * mm, bottomMargin=17 * mm,
                        title="Guide des administrateurs - Plateforme de vote", author="Comité électoral")
doc.build(s, onFirstPage=decor, onLaterPages=decor)
print(out)
