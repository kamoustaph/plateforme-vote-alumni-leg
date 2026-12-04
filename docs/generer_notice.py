"""Génère la notice d'utilisation pour les électeurs (A4, une page), aux couleurs du logo.

Usage : python3 docs/generer_notice.py [adresse-de-la-plateforme]
"""
import sys
from pathlib import Path

from reportlab.lib.colors import HexColor, white
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import Image, Paragraph, SimpleDocTemplate, Spacer, Table, TableStyle

ROOT = Path(__file__).resolve().parent.parent
URL = sys.argv[1] if len(sys.argv) > 1 else "https://vote.alumni-leg-diourbel.org"
NAVY, BLUE, RED, GREEN, SKY = (HexColor(c) for c in ("#002060", "#012c82", "#d01018", "#007038", "#e8f1f8"))

FONTS = "/usr/share/fonts/truetype/dejavu/"
pdfmetrics.registerFont(TTFont("Sans", FONTS + "DejaVuSans.ttf"))
pdfmetrics.registerFont(TTFont("Sans-Bold", FONTS + "DejaVuSans-Bold.ttf"))
pdfmetrics.registerFontFamily("Sans", normal="Sans", bold="Sans-Bold", italic="Sans", boldItalic="Sans-Bold")
pdfmetrics.registerFont(TTFont("Serif-Bold", FONTS + "DejaVuSerif-Bold.ttf"))
pdfmetrics.registerFont(TTFont("Serif-Italic", FONTS + "DejaVuSerif-Italic.ttf"))

body = ParagraphStyle("body", fontName="Sans", fontSize=10, leading=14)
bold = ParagraphStyle("bold", parent=body, fontName="Sans-Bold")
small = ParagraphStyle("small", parent=body, fontSize=8.5, leading=11, textColor=HexColor("#5b6785"))
title = ParagraphStyle("title", fontName="Serif-Bold", fontSize=19, leading=23, textColor=NAVY, alignment=1)
pole = ParagraphStyle("pole", fontName="Serif-Bold", fontSize=9, textColor=BLUE, alignment=1, spaceAfter=4)
network = ParagraphStyle("net", fontName="Serif-Bold", fontSize=11.5, textColor=NAVY)
sub = ParagraphStyle("sub", fontName="Serif-Italic", fontSize=8.5, textColor=HexColor("#5b6785"))
committee = ParagraphStyle("c", fontName="Sans-Bold", fontSize=8.5, textColor=BLUE)
step_title = ParagraphStyle("st", parent=bold, textColor=NAVY, fontSize=10.5)

out = ROOT / "docs" / "notice-electeurs.pdf"
doc = SimpleDocTemplate(str(out), pagesize=A4, leftMargin=18 * mm, rightMargin=18 * mm,
                        topMargin=14 * mm, bottomMargin=14 * mm,
                        title="Notice de vote - Réseau des Alumni du LEG", author="Comité électoral")

header = Table([[Image(str(ROOT / "frontend/public/logo.jpg"), 20 * mm, 20 * mm),
                 [Paragraph("R É S E A U &nbsp; D E S &nbsp; A L U M N I &nbsp; D U &nbsp; L E G", network),
                  Paragraph("Lycée d’Enseignement Général de Diourbel", sub),
                  Paragraph("Comité électoral", committee)]]],
               colWidths=[24 * mm, None])
header.setStyle(TableStyle([("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
                            ("LINEBELOW", (0, 0), (-1, 0), 1.5, RED)]))

steps = [
    ("1. Ouvrez la plateforme", f"Depuis votre téléphone ou un ordinateur : <b>{URL}</b> "
     "(adresse sécurisée en https). La page d’accueil indique la date et les heures d’ouverture et de clôture "
     "(heure de Dakar)."),
    ("2. Inscrivez-vous (obligatoire)", f"Une seule fois, avant ou pendant le vote : <b>{URL}/inscription</b> "
     "(bouton « S’inscrire »). Saisissez prénom(s), nom, numéro WhatsApp et adresse e-mail, puis le "
     "<b>code de confirmation</b> reçu par e-mail. Inscrit(e) pendant le vote, vous accédez directement à vos bulletins."),
    ("3. Identifiez-vous pour voter", "À l’ouverture, touchez <b>Voter</b>, puis saisissez l’<b>adresse e-mail</b> "
     "de votre inscription. Diaspora : pour le numéro, indiquez l’indicatif (ex. +33…)."),
    ("4. Saisissez votre code personnel", "Vous recevez un code à 6 chiffres, valable 10 minutes et utilisable une seule fois. "
     "Pensez à vérifier vos courriers indésirables. <b>Ne le communiquez à personne.</b>"),
    ("5. Votez pour les 13 postes", "Un bulletin par poste, vice-présidences comprises. Chaque candidat(e) apparaît avec sa photo. "
     "<b>Plusieurs candidat(e)s</b> : choisissez-en un(e) seul(e). <b>Candidat(e) unique</b> : choisissez "
     "<b>Pour</b>, <b>Contre</b> ou <b>Neutre</b>."),
    ("6. Vérifiez le récapitulatif", "Tous vos choix sont résumés. Touchez <b>Modifier</b> pour corriger un choix."),
    ("7. Validez définitivement", "Touchez <b>Valider définitivement mon vote</b> puis confirmez. Le message "
     "« Votre vote a bien été enregistré » s’affiche. <b>Après validation, plus aucune modification n’est possible.</b>"),
]
rows = [[Paragraph(t, step_title), Paragraph(d, body)] for t, d in steps]
table = Table(rows, colWidths=[48 * mm, None])
table.setStyle(TableStyle([
    ("VALIGN", (0, 0), (-1, -1), "TOP"),
    ("BACKGROUND", (0, 0), (0, -1), SKY),
    ("LINEBELOW", (0, 0), (-1, -2), 0.5, HexColor("#d8e1ee")),
    ("BOX", (0, 0), (-1, -1), 0.8, NAVY),
    ("TOPPADDING", (0, 0), (-1, -1), 7), ("BOTTOMPADDING", (0, 0), (-1, -1), 7),
    ("LEFTPADDING", (0, 0), (-1, -1), 7), ("RIGHTPADDING", (0, 0), (-1, -1), 7),
]))

secret = Table([[Paragraph("<b>Votre vote est secret.</b> Personne, y compris les administrateurs, ne peut savoir pour qui "
                           "vous avez voté : votre identité est enregistrée séparément du contenu de vos bulletins. "
                           "Vos numéro et adresse e-mail ne servent qu’au vote et ne sont jamais affichés publiquement.",
                           ParagraphStyle("w", parent=body, textColor=white))]], colWidths=[None])
secret.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, -1), NAVY), ("LEFTPADDING", (0, 0), (-1, -1), 9),
                            ("RIGHTPADDING", (0, 0), (-1, -1), 9), ("TOPPADDING", (0, 0), (-1, -1), 8),
                            ("BOTTOMPADDING", (0, 0), (-1, -1), 8)]))

help_table = Table([[Paragraph("<b>Un problème ?</b> Code non reçu : attendez une minute puis « Renvoyer le code ». "
                               "Contact non reconnu, ou toute autre difficulté : contactez le Comité électoral "
                               "(Pôle candidatures) avant la clôture du scrutin.", body)]], colWidths=[None])
help_table.setStyle(TableStyle([("BOX", (0, 0), (-1, -1), 1.2, GREEN), ("LEFTPADDING", (0, 0), (-1, -1), 9),
                                ("TOPPADDING", (0, 0), (-1, -1), 7), ("BOTTOMPADDING", (0, 0), (-1, -1), 7)]))

doc.build([
    header, Spacer(1, 7 * mm),
    Paragraph("P Ô L E &nbsp; C A N D I D A T U R E S", pole),
    Paragraph("Comment voter en ligne", title),
    Paragraph("Élection des membres du Bureau central", ParagraphStyle("s2", parent=sub, fontSize=10.5, alignment=1)),
    Spacer(1, 6 * mm), table, Spacer(1, 5 * mm), secret, Spacer(1, 4 * mm), help_table, Spacer(1, 4 * mm),
    Paragraph("Notice à diffuser avec le communiqué annonçant le jour du vote.", small),
])
print(out)
