#!/usr/bin/env python3
"""Genereert de Android strings.xml (nl/en/de/fr/es) uit de iOS Localizable.xcstrings,
zodat iOS en Android dezelfde teksten houden. Draai opnieuw na een tekstwijziging in iOS:
    python3 android/tools/maak_strings.py
Standaard (values/) = Engels, values-nl = Nederlands (de brontaal)."""
import json, os, re
from xml.sax.saxutils import escape

HIER = os.path.dirname(os.path.abspath(__file__))
XC = os.path.join(HIER, "../../ios/Molenwind/Localizable.xcstrings")
RES = os.path.join(HIER, "../app/src/main/res")
TALEN = ["nl", "en", "de", "fr", "es"]

# Android-naam -> Nederlandse sleutel in xcstrings
UIT_IOS = {
    "tab_mijn_molen": "Mijn molen", "tab_ontdekken": "Ontdekken", "tab_over": "Over",
    "kies_je_molen": "Kies je molen", "kies_uitleg": "Kies de molen waar je maalt. Je ziet dan de wind, de windrichting en de stoten op precies die plek.",
    "molen_kiezen": "Molen kiezen", "andere_molen": "Andere molen kiezen", "in_de_buurt": "In de buurt", "alle_molens": "Alle molens",
    "naam_of_plaats": "Naam of plaats", "sluit": "Sluit", "wind_uit": "Wind uit %@", "graden_kruien": "%lld° · kruien naar %@",
    "wind": "Wind", "stoten": "Stoten", "bft": "Bft %lld", "stoten_bft": "stoten %lld",
    "maal_te_weinig": "Te weinig wind", "maal_goed": "Goed maalweer", "maal_stevig": "Stevige wind — minder zeil", "maal_stil": "Te hard — stilzetten",
    "omslag_hint": "Rond %@ draait de wind naar %@ — opnieuw kruien.",
    "meldingen": "Meldingen", "meldingen_uitleg": "Bij windomslag (30 min vooraf) en harde wind (1 uur vooraf)",
    "meldingen_uit_titel": "Meldingen staan uit", "ok": "OK",
    "komende_12": "Komende 12 uur", "geen_winddata": "Geen winddata", "wind_ophalen": "Wind ophalen…",
    "wind_fout": "Kon de wind niet ophalen. Trek omlaag om opnieuw te proberen.",
    "meer_kaart": "Meer: kaart & verwachting", "wind_bron": "Windverwachting: KNMI Harmonie (2 km) via Open-Meteo, CC-BY 4.0. Wind op 10 m hoogte. Alleen een hulpmiddel — de molenaar beslist.",
    "ontdek_molens": "Ontdek molens", "foto_credit": "Foto: %@, CC-BY-SA", "type": "Type", "functie": "Functie", "bouwjaar": "Bouwjaar",
    "draaidag_goed": "Goede draaidag: genoeg wind om te malen. Of hij draait, hangt af van de molenaar.",
    "draaidag_slecht": "Weinig kans dat hij draait: te weinig of te veel wind.",
    "website": "Website", "route": "Route", "dit_is_mijn_molen": "Dit is mijn molen", "maak_mijn_molen": "Maak dit mijn molen",
    "openingstijden": "Openingstijden", "nu_open": "Nu open", "nu_gesloten": "Nu gesloten",
    "tijden_bron": "Bron: OpenStreetMap. Controleer bij twijfel de website van de molen.", "tijden_onbekend": "Nog onbekend voor deze molen.",
    "wimpel_tip": "Als de molen draait, is de molenaar aanwezig. Je kunt dan vragen of je de molen kunt bezoeken.", "gesloten": "gesloten",
    "over_tekst": "Gratis en open source. Voor molenaars die de wind willen weten, en voor iedereen die molens wil ontdekken.",
    "trakteer": "Trakteer de molenaar", "fooi_vrijwillig": "Een fooi is vrijwillig. Alle functies blijven gratis.", "binnenkort": "binnenkort",
    "steun_molens": "Steun de molens zelf", "beoordelen": "Beoordelen", "schrijf_review": "Schrijf een review",
    "review_helpt": "Een review helpt andere molenaars en molenliefhebbers de app te vinden.", "bronnen": "Bronnen",
    "bron_molens": "Molens", "bron_molens_tekst": "Rijksdienst voor het Cultureel Erfgoed, gebaseerd op gegevens van De Hollandsche Molen (publiek domein)",
    "bron_fotos": "Foto's", "bron_fotos_tekst": "Beeldbank RCE, CC-BY-SA; fotograaf staat bij elke foto",
    "bron_wind_tekst": "KNMI Harmonie via Open-Meteo, CC-BY 4.0", "bron_tijden_tekst": "© OpenStreetMap-bijdragers, ODbL", "bron_kaarten": "Kaarten",
    "hulpmiddel": "De windinformatie is een hulpmiddel. De molenaar beslist zelf of en hoe er gedraaid wordt.",
    "fooi_koffie": "Kop koffie voor de molenaar", "fooi_koffie_uitleg": "Even bijkomen op de stelling.",
    "fooi_meel": "Zak molenmeel", "fooi_meel_uitleg": "Vers van de steen gemalen.",
    "fooi_zeil": "Nieuw zeil", "fooi_zeil_uitleg": "Zodat de wieken weer vol in de wind staan.",
    "fooi_steen": "Molensteen", "fooi_steen_uitleg": "Het zware werk. Heel erg bedankt!",
    "fooi_dank": "Dank je wel! Hiermee blijft Molenwind gratis en draaien de molens door. 🌬️",
    "fooi_wacht": "Je fooi wacht nog op goedkeuring.", "fooi_fout": "Er ging iets mis: %@",
    "melding_omslag_titel": "Windomslag bij %@", "melding_omslag_tekst": "Rond %@ draait de wind naar %@ (nu %@). Tijd om te kruien.",
    "melding_storm_titel": "Harde wind bij %@", "melding_storm_tekst": "Rond %@ verwacht: Bft %lld, stoten Bft %lld. Denk aan stilzetten.",
    "kompas_label": "Wind uit %@, %lld graden",
    "bft_0": "windstil", "bft_1": "zwak", "bft_3": "matig", "bft_5": "vrij krachtig", "bft_6": "krachtig", "bft_7": "hard",
    "bft_8": "stormachtig", "bft_9": "storm", "bft_10": "zware storm", "bft_11": "zeer zware storm", "bft_12": "orkaan",
    "functie_korenmolen": "korenmolen", "functie_poldermolen": "poldermolen", "functie_zaagmolen": "zaagmolen",
    "functie_industriemolen": "industriemolen", "functie_koren_industriemolen": "koren-/industriemolen",
    "functie_koren_zaagmolen": "koren-/zaagmolen", "functie_onbekend": "onbekend",
}

# Teksten die op Android anders zijn dan op iOS (Play Store, browser, andere kaarten).
EIGEN = {
    "app_name": dict(nl="Molenwind", en="Molenwind", de="Molenwind", fr="Molenwind", es="Molenwind"),
    "steun_molens_uitleg": dict(
        nl="Opent de site van De Hollandsche Molen in je browser. Molenwind heeft geen band met die vereniging; dit is alleen een doorverwijzing.",
        en="Opens the De Hollandsche Molen website in your browser. Molenwind is not affiliated with this association; this is just a link.",
        de="Öffnet die Website von De Hollandsche Molen im Browser. Molenwind ist nicht mit diesem Verein verbunden; dies ist nur ein Link.",
        fr="Ouvre le site de De Hollandsche Molen dans votre navigateur. Molenwind n’est pas lié à cette association ; il s’agit d’un simple lien.",
        es="Abre la web de De Hollandsche Molen en tu navegador. Molenwind no tiene relación con esta asociación; es solo un enlace."),
    "bron_kaarten_tekst": dict(
        nl="© OpenStreetMap-bijdragers (ODbL); luchtfoto’s Esri World Imagery",
        en="© OpenStreetMap contributors (ODbL); aerial imagery Esri World Imagery",
        de="© OpenStreetMap-Mitwirkende (ODbL); Luftbilder Esri World Imagery",
        fr="© contributeurs OpenStreetMap (ODbL) ; images aériennes Esri World Imagery",
        es="© colaboradores de OpenStreetMap (ODbL); imágenes aéreas Esri World Imagery"),
    "meldingen_uit_tekst": dict(
        nl="Zet meldingen voor Molenwind aan in de instellingen van je telefoon.",
        en="Turn on notifications for Molenwind in your phone’s settings.",
        de="Aktiviere Mitteilungen für Molenwind in den Einstellungen deines Telefons.",
        fr="Activez les notifications de Molenwind dans les réglages de votre téléphone.",
        es="Activa las notificaciones de Molenwind en los ajustes de tu teléfono."),
    "instellingen": dict(nl="Instellingen", en="Settings", de="Einstellungen", fr="Réglages", es="Ajustes"),
    "kanaal_naam": dict(nl="Windmeldingen", en="Wind alerts", de="Windmeldungen", fr="Alertes vent", es="Avisos de viento"),
    "kanaal_uitleg": dict(
        nl="Windomslag en harde wind bij je eigen molen",
        en="Wind shifts and strong wind at your own windmill",
        de="Winddrehung und starker Wind an deiner Mühle",
        fr="Changements de vent et vent fort à votre moulin",
        es="Cambios de viento y viento fuerte en tu molino"),
    "locatie_uitleg": dict(
        nl="Molenwind gebruikt je locatie alleen om molens in de buurt te tonen. Je locatie verlaat je telefoon niet.",
        en="Molenwind only uses your location to show nearby windmills. Your location never leaves your phone.",
        de="Molenwind nutzt deinen Standort nur, um Mühlen in der Nähe zu zeigen. Dein Standort verlässt dein Telefon nicht.",
        fr="Molenwind utilise votre position uniquement pour afficher les moulins proches. Votre position ne quitte pas votre téléphone.",
        es="Molenwind solo usa tu ubicación para mostrar molinos cercanos. Tu ubicación no sale de tu teléfono."),
    "betaling_onbekend": dict(
        nl="Fooien zijn nog niet beschikbaar in Google Play.",
        en="Tips are not available in Google Play yet.",
        de="Trinkgelder sind in Google Play noch nicht verfügbar.",
        fr="Les pourboires ne sont pas encore disponibles sur Google Play.",
        es="Las propinas aún no están disponibles en Google Play."),
    "openstreetmap_link": dict(nl="Bekijk of verbeter op OpenStreetMap", en="View or improve on OpenStreetMap",
        de="Auf OpenStreetMap ansehen oder verbessern", fr="Voir ou améliorer sur OpenStreetMap", es="Ver o mejorar en OpenStreetMap"),
}

def android_fmt(s):
    """%@ en %lld -> genummerde Android-plaatshouders; losse % escapen."""
    n = [0]
    def sub(m):
        n[0] += 1
        return f"%{n[0]}$" + ("s" if m.group(0) == "%@" else "d")
    s = re.sub(r"%@|%lld", sub, s)
    s = re.sub(r"%(?!\d+\$)", "%%", s)
    return s

def xml_tekst(s):
    s = escape(s).replace("'", "\\'").replace('"', '\\"')
    if s.startswith("@") or s.startswith("?"):
        s = "\\" + s
    return s

def main():
    d = json.load(open(XC))["strings"]
    per_taal = {t: {} for t in TALEN}
    for naam, sleutel in UIT_IOS.items():
        if sleutel not in d:
            raise SystemExit(f"Sleutel ontbreekt in xcstrings: {sleutel!r}")
        loc = d[sleutel].get("localizations", {})
        for t in TALEN:
            waarde = sleutel if t == "nl" else loc.get(t, {}).get("stringUnit", {}).get("value") or sleutel
            per_taal[t][naam] = android_fmt(waarde)
    for naam, vertalingen in EIGEN.items():
        for t in TALEN:
            per_taal[t][naam] = vertalingen[t]
    for t in TALEN:
        map_ = "values" if t == "en" else f"values-{t}"
        os.makedirs(os.path.join(RES, map_), exist_ok=True)
        with open(os.path.join(RES, map_, "strings.xml"), "w") as f:
            f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Gegenereerd door tools/maak_strings.py; niet met de hand bewerken. -->\n<resources>\n')
            for naam in sorted(per_taal[t]):
                f.write(f'    <string name="{naam}">{xml_tekst(per_taal[t][naam])}</string>\n')
            f.write("</resources>\n")
    print("strings.xml geschreven voor", ", ".join(TALEN))

main()
