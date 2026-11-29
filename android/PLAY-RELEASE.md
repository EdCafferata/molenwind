# Molenwind Android: Google Play-release

**Package:** `info.cafferata.molenwind` · **Versie:** 1.0 (vc1) · AAB: `android-release-builds/molenwind-1.0-vc1.aab` (NAS)
Signing: upload-sleutel `android-release-keys/molenwind-release.keystore`, wachtwoorden in `~/.gradle/gradle.properties` (`MOLENWIND_*`).

## 1. App aanmaken (Ed, Play Console)
Alle apps → App maken → naam "Molenwind", standaardtaal Nederlands, App, Gratis. Daarna kan de rest via de Play API
(scripts `play_api.py` / `play_release.py`, service-account `the-it-crowd.json`; het account moet ook rechten op deze app krijgen).

## 2. Store-vermelding
Teksten en afbeeldingen staan klaar in `fastlane/metadata/android/` (nl-NL, en-US, de-DE, fr-FR, es-ES):
titel, korte en volledige beschrijving, icoon (512), feature graphic (1024×500), 5 telefoon-screenshots (1080×2160).
Categorie: **Weer** (of Reizen & lokaal). Contact: website `https://cafferata.info/molenwind/`, privacy `https://cafferata.info/molenwind/privacy.html`.

## 3. App-content
- **Privacybeleid:** `https://cafferata.info/molenwind/privacy.html`
- **Advertenties:** nee. **Doelgroep:** 13+ (geen kinderapp). **Contentclassificatie (IARC):** alles "nee" → PEGI 3.
- **Data safety** (les van BVK/RNH, 28 nov: kaarttegels tellen als delen van een geschatte locatie):
  - *Locatie → Geschatte locatie:* **verzameld én gedeeld** (kaarttegels van OpenStreetMap/Esri worden opgehaald voor het
    gebied rond je positie), verplicht, doel: app-functionaliteit. Niet opgeslagen op een server van de ontwikkelaar.
  - Geen andere gegevenstypen. Geen account, dus geen accountverwijdering nodig.
  - Versleuteld onderweg: ja (alles HTTPS). Gegevens verwijderen op verzoek: niet van toepassing (niets bewaard).
  - Fooien via Google Play: aankoopgegevens worden door Google verwerkt, niet door de app.
- **Overheid / financiële functies / gezondheid:** nee.

## 4. Fooien (optioneel, kan later)
Producten → In-app-producten, 4 × verbruiksartikel met precies deze id's (gelijk aan iOS):
`info.cafferata.molenwind.fooi.koffie`, `.fooi.meel`, `.fooi.zeil`, `.fooi.molensteen`. Zolang ze er niet zijn toont de app "binnenkort".

## 5. Vóór indienen
Eerst de skill **pre-release-app-review** (verplicht), en Ed test de app op een echt toestel (intern testkanaal).
