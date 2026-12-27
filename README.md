# Selli

Native Android-App für zwei verbundene Konten mit gemeinsamem Kalender, Standortkarte, Haushalt, Ideen und Kosten.

- **Stack:** Kotlin + Jetpack Compose, Widget (v2) via Jetpack Glance
- **Kalenderquellen:** Google Calendar API mit gegenseitiger ACL-Freigabe und lesende ICS-/Webcal-Feeds
- **Dienste:** Google Calendar und ICS für Kalender, Supabase für Standort, Kosten, Ideen und Haushalt. Die App spricht direkt mit den Diensten.

Der [Arbeitsstand](docs/arbeitsstand.md) beschreibt den Prüfstand und die offenen Punkte. Historische Designs und Pläne liegen unter [docs/superpowers](docs/superpowers).

## Setup

1. Projekt in Android Studio öffnen (Gradle-Sync läuft beim ersten Öffnen automatisch)
2. `local.properties` lokal um die benötigten, nicht versionierten Werte ergänzen (Google-OAuth-Client-Konfiguration, ICS-Feed-URLs, Places-API-Schlüssel)
3. Build & Run über Android Studio oder `./gradlew assembleDebug`

### Lokale Konfiguration

Diese Werte gehören lokal in `local.properties` und werden als `BuildConfig`-Felder bereitgestellt. Keine dieser Angaben wird versioniert:

```properties
selli.googleServerClientId=...
selli.icsFeedUrl=...
selli.melliIcsFeedUrl=...
selli.placesApiKey=...
selli.supabaseUrl=...
selli.supabaseAnonKey=...
selli.mapsApiKey=...
```

- `selli.supabaseUrl` — Projekt-URL der gemeinsamen Supabase-Instanz
- `selli.supabaseAnonKey` — anon key derselben Instanz (**NIE** der `service_role` key)
- `selli.mapsApiKey` — Google-Maps-Android-Schlüssel; **Maps SDK for Android** muss in der
  Cloud Console aktiviert sein

Fehlt die Supabase-Konfiguration, sind die gemeinsamen Cloud-Funktionen
einschließlich der Standortfreigabe inaktiv. Die Kalenderquellen bleiben nutzbar.

### Signatur

Debug-Builds können mit einem festen, projektspezifischen Keystore signiert werden. Trage
dazu diese Werte lokal in `local.properties` ein (ohne Werte im Repository abzulegen):

```properties
selli.signing.storeFile=~/pfad/zum/selli-debug.keystore
selli.signing.storePassword=...
selli.signing.keyAlias=...
selli.signing.keyPassword=...
```

Lege den Keystore außerhalb des Repositorys ab und sichere die Datei unbedingt separat.
Geht sie verloren, brauchst du einen neuen SHA-1; installierte Builds müssen neu installiert
werden. Trage den neuen SHA-1 in der Google Cloud Console bei der Maps-/Places-Schlüssel-
Restriktion und beim Android-OAuth-Client nach.

### Places-API-Schlüssel

`selli.placesApiKey` speist die Adressvorschläge im Ortsfeld. Der Schlüssel braucht in der
Google Cloud Console die **Places API (New)** und ist auf Android-Apps beschränkt. In der
Schlüssel-Restriktion müssen Paketname und Signatur-Fingerabdruck eingetragen sein:

- Paketname: `com.prehmus.selli`
- SHA-1 des verwendeten Keystores — für Debug-Builds den konfigurierten Pfad aus
  `selli.signing.storeFile` einsetzen:
  `keytool -list -v -keystore <konfigurierter-keystore-pfad> -alias <selli.signing.keyAlias> -storepass <selli.signing.storePassword>`

Ein Release-Build mit anderem Keystore braucht einen **zusätzlichen** Eintrag in derselben
Restriktion, sonst antwortet die API mit `403 PERMISSION_DENIED`. Die App liest Paketname und
Fingerabdruck zur Laufzeit aus der eigenen Signatur (`data/places/AndroidAppIdentity.kt`) und
schickt sie als `X-Android-Package`/`X-Android-Cert` mit — hartkodiert ist nichts.

Fehlt der Schlüssel oder ist er ungültig, bleibt das Ortsfeld ein normales Textfeld ohne
Vorschläge; Termine lassen sich weiterhin uneingeschränkt speichern.

## Gestaltung und Bedienung

Selli folgt der Hell- und Dunkeleinstellung von Android. Die Landschaften,
Illustrationen und Posen sind in der App enthalten. Der Kalender lässt die
Tagesliste frei, das **+** für einen neuen Termin steht neben **Monat**, **Woche** und **Tag**.
Bei großer Schrift lassen sich Monatsraster und Tagesliste getrennt scrollen.

## Wir

Auf der Startseite öffnet ein Tipp auf die Wir-Zeit den Kalender. Darunter führen
die Karten **Haushalt**, **Ideen** und **Kosten** zu den gemeinsamen Bereichen.
Die untere Navigationsleiste enthält **Kalender**, **Wir** und **Standort**.
In den drei Unterseiten bleibt **Wir** ausgewählt. Ein Tipp darauf oder die
Zurück-Funktion öffnet wieder die Übersicht.

Auf der schwebenden Insel zeigt Sellis Position den Fortschritt von der
Terminerstellung bis zur nächsten Wir-Zeit. Fehlt das Erstellungsdatum,
bleibt Selli zunächst am Weganfang. Am Termintag feiert Selli am Herztor.
Ohne Termin denkt Selli über die nächste Wir-Zeit nach. Sind in Android
die Animationen ausgeschaltet, bleibt die Szene als Standbild sichtbar.

Für einen weiteren Einstieg die Liste der `WirEntry`-Einträge in
[`HomeScreen`](app/src/main/java/com/prehmus/selli/ui/home/HomeScreen.kt) ergänzen
und das Ziel in [`SelliShell`](app/src/main/java/com/prehmus/selli/ui/shell/SelliShell.kt)
verbinden.

### Haushalt

Unter **Wir → Haushalt** können beide Konten Aufgaben anlegen und für sich selbst
als erledigt eintragen. Jede Erledigung zählt einzeln. Änderungen am Namen oder
Punktwert und das Entfernen einer Aufgabe lassen bisherige Einträge bestehen.
Beide sehen die letzten 30 Erledigungen im gewählten Zeitraum und können eigene
Einträge dort zurücknehmen. Anzahl und Punkte umfassen den gesamten Zeitraum.
Die Prozentangaben beziehen sich auf die Punkte. Woche und Monat beginnen am
Montag bzw. Monatsersten um 00:00 Uhr in `Europe/Berlin`.

Für eine neue Instanz zuerst die [Supabase-Basis samt Mitgliederliste](docs/runbooks/supabase-scharfstellen.md)
einrichten, danach die [Haushaltsmigration](supabase/migrations/20261227101440_selli_household.sql)
einmal anwenden. Ohne Supabase-Anmeldung können keine Erledigungen gespeichert werden.

## Standort und Navigation

**Orte** blendet antippbare Orte auf der Karte ein oder aus. Die Einstellung
bleibt auf diesem Gerät gespeichert. **In der Nähe → Orte auf der Selli-Karte
zeigen** zoomt auf die eigene letzte Position, blendet Orte ein und pausiert
gegebenenfalls das Folgen. Ein Tipp auf einen Ort bietet Details und Routen an.
Die [Ortssymbole](https://developers.google.com/maps/documentation/android-sdk/poi)
stammen aus dem vorhandenen Maps SDK for Android. Welche erscheinen, hängt
vom Kartenausschnitt und vom Zoom ab.

Die Kategorien Restaurants, Cafés, Sehenswürdigkeiten und Parks öffnen eine
Trefferliste in Google Maps. Maps bestimmt dafür die Umgebung selbst. Der
Suchlink enthält nur die gewählte Kategorie mit dem Zusatz „in der Nähe“.

**Route zu …** zeigt Alter und Genauigkeit der zuletzt geteilten Position.
Für die Route zur anderen Person braucht ihr eine gültige Anmeldung und eine
verfügbare Position. Eine Live-Freigabe ist optional. Wählt Auto, Fußweg,
Fahrrad oder ÖPNV und bestätigt den Wechsel zu Google Maps. Das Ziel bleibt bei
einer laufenden Freigabe fest. Wenn die Person weitergeht, öffnet die Route
erneut aus Selli. Die [Maps-Links](https://developers.google.com/maps/documentation/urls/get-started)
enthalten keine eigene Startposition und keine Kontodaten. Fehlt die Maps-App,
versucht Android, den Link beispielsweise im Browser zu öffnen.

## Konventionen

[`AGENTS.md`](./AGENTS.md) regelt die Zusammenarbeit mehrerer KI-Anbieter, die unabhängige Prüfung und die Konventionen für `data/`, `domain/` und `ui/`.
