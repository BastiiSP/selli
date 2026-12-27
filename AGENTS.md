# Selli – Projektanweisungen

Native Android-App für zwei verbundene Konten: Kalender zusammenführen, gemeinsame Termine, Standort, Kosten und Ideen. Kotlin und Jetpack Compose; Widget via Jetpack Glance. Google Calendar und lesende ICS-/Webcal-Feeds bleiben Kalenderquellen. Supabase ergänzt Standort, Kosten und Ideen; kein Ersatz für die Kalender-Anbindung. Kalender beim Öffnen aktualisieren; Kalender-Push bleibt ein späteres Vorhaben.

## Entwicklung

- Vor Änderungen ein verfügbares LSP-Werkzeug zur Strukturprüfung nutzen. Fehlenden Zugriff ausweisen.
- UI verwendet State-Hoisting und unidirektionalen Datenfluss; Business-Logik bleibt in `domain`/`data`, dort keine UI-Framework-Imports. Kotlin-Stil ktlint-kompatibel.
- Vorhandene Design-Tokens und Assets verwenden.

## Verbindliches Design

- Für die gesamte App und alle neuen Funktionen gilt ein eigenständiger, von Studio Ghibli inspirierter Stil. Handgemalte Aquarell- und Gouachelandschaften, warme Lichtstimmungen, üppige Wiesen, organische Baumkronen, moosige Felsen und atmosphärische Wolken verbinden die Ansichten. Keine Filmszenen, Logos oder bekannten Figuren übernehmen.
- Auch Anmeldung, Lade-, Leer- und Erfolgszustände, Dialoge und Widgets gehören in diese Welt. Auf dichten Arbeitsflächen genügen ruhige Papierfarben, gemalte Randmotive und weiche Schatten. Daten, Karte, Bedienelemente und Fokus bleiben klar lesbar. Das Kalender-Grid mit Tagesdetail, runden Zellen und Personenfarben als Pills bleibt erhalten.
- Wind in Gras und Blüten, Lichtreflexe auf Wasser und Glühwürmchen sparsam einsetzen. Androids Einstellung für abgeschaltete Animationen beachten. Hell und Dunkel, große Schrift und kompakte Ansichten prüfen.
- Personenfarben: Lila `#7E58B4` und Grün `#3E8A5C` im Light Theme, `#B49BD9` und `#7FC79A` im Dark Theme; Soft-Töne aus `ui/theme/Color.kt`.
- Gemeinsame Termine bekommen `selliGradient()`; Lila-Grün-Verlauf auch für Header, Icon und Splash.
- Dark Mode folgt dem System ohne manuellen Umschalter; abgestimmte entsättigte Varianten statt Invertierung.
- Nunito Regular/SemiBold/Bold/ExtraBold liegt statisch in `res/font/` für Titel/UI; Fließtext bleibt Systemschrift. Keine Netz-/Play-Services-Abhängigkeit der Schriften.
- Selli bleibt das eigene, von Rußbolden inspirierte dunkle Fellknäul mit großen Augen. Silhouette und Charakter bewahren. Bestehende WebP-Posen in `res/drawable-nodpi/` für Idle, Laden, Leerzustand, Feiern, Nachdenken und Reise verwenden.
- Wir-Zeit-Szene: Reise entlang des Pfads von Erstellung bis Beginn; am Termin feiern, ohne Termin nachdenken. `domain/countdown/WirZeitCountdown.kt` liefert Logik, `ui/home/WirZeitJourneyScene.kt` Darstellung.
- Für beschriftete Akzentflächen `personLabelColor()` oder `selliGradient()` mit `onAccentColor()` verwenden. Über gemalten Kulissen eine kontrastreiche Fläche in Texthöhe vorsehen.
- River Spirit ist eine langsam driftende Begleitfigur des Homescreens, kein Maskottchen-Ersatz. Bestehende gezeichnete Avatare mit Personenfarben-Ring verwenden, keine Fotos.
- Schmaler globaler Verlauf-Header mit Wortmarke/Profil-Avatar und schmale Navigation `Kalender | Wir | Standort`. `Wir` ist Startziel. Profil/Einstellungen als eigene Vollbildroute über dem Gerüst.
- Kalender-Zeitraumtitel, Blättern und Refresh in `CalendarPeriodBar`. Termin-Plus neben der Ansichtsauswahl halten, damit die Tagesliste frei bleibt. Entfernte Mood-Icon-UI nicht wieder einführen; gespeicherte `LayoutPreferences.headerCollapsed` erhalten.
- Unter `Wir` öffnet die Reise-Szene mit River Spirit den Kalender. Darunter führen erweiterbare Karten zu Haushalt, Ideen und Kosten. Auf diesen Unterseiten bleibt `Wir` ausgewählt. Weitere gemeinsame Funktionen hier ergänzen. Die separate Terminliste entfällt.
- Profil enthält eigenes/verbundenes Google-Konto, „Ausgeblendet & angepasst“ und „Konto wechseln“.
- Standortkarte: Personenfarben/Avatare, Pin-Anker 0,92, systemabhängige warme Kartenstile. Antippbare Orte in Hell und Dunkel standardmäßig anzeigen. Die Option zum Ausblenden der Orte betrifft nur die Kartenansicht. Transit-Labels bleiben aus. Bewegung linear über 1,2 s, Frische statt Distanzanzeige. Kein Standort-Ein/Aus-Schalter.
- Routen und Details erst auf ausdrückliche Auswahl in Google Maps öffnen. Bei einer Route zum anderen Konto Messalter, Genauigkeit und das feste Ziel verständlich machen. Bei der Übergabe keine Kontodaten, Personennamen oder eigene Startposition anhängen. Die Karte löst keine zusätzliche Standorterfassung aus.
- Illustrationen einmalig während der Entwicklung erzeugen und statisch bündeln; keine Bildgenerierung oder Keys zur Laufzeit.
- App-Icon kann bei Launcher-Masken an Rändern knapp sein; bekannte Einschränkung, kein pauschaler Blocker.

## Daten- und Funktionsgrenzen

- Google-ACL für gegenseitige Detailfreigabe erhalten; Kalenderquellen unabhängig behandeln, Fehler sichtbar anzeigen.
- Wir-Zeit-Kategoriewechsel setzt/entfernt den verbundenen Google-Teilnehmer.
- Entfernen unterscheidet eigenes echtes Löschen, eigene Wir-Zeit mit Storno beim Partner, Partner-Wir-Zeit mit Lösch-Anfrage und übrige lokale Ausblendung. `selli:deleteRequestedBy` in `extendedProperties.shared` nutzt bestehende Benachrichtigungen. Schreibrecht auf eingeladener Kopie nicht unterstellen; Fallback erhalten und am Gerät prüfen.
- Organisator auswerten: Einladungen nicht pauschal als `GOOGLE_OWN` behandeln. Sehr alte Einträge ohne Organisator bleiben eine dokumentierte Einschränkung; kein behaupteter iCalUID-Fallback.
- ICS MONTHLY/YEARLY erscheint bislang nur am Startdatum; fehlendes `created` hält die Reise-Figur am Anfang. Nicht als vollständig gelöst darstellen.
- Standort: Google-Login additiv per ID-Token mit selbst erneuernder Supabase-Sitzung koppeln. Eine Position pro Konto via Upsert, Realtime mit 60-s-Polling-Fallback (15 s bei aktiver Live-Freigabe); Allowlist/RLS begrenzt auf die zwei Konten.
- Standortmodi gemäß [Grundkonzept](docs/superpowers/specs/2026-10-23-standort-live-freigabe-design.md). Normalbetrieb im Foreground-Service mit BALANCED alle 15 min ohne Distanzfilter. Live-Freigabe nur ausdrücklich und befristet für eine der [angebotenen Laufzeiten](app/src/main/java/com/prehmus/selli/domain/location/LiveShare.kt) von 15 min bis 8 h mit GPS 10 s und Upload alle 10–60 s. `live_until` nie im Positions-Upsert. Außerhalb der Live-Freigabe kein Dauer-GPS.
- Vor Datenänderungen Migrationen und vorhandene Specs/Pläne unter `docs/superpowers/` lesen; Standort-Inbetriebnahme unter `docs/runbooks/supabase-scharfstellen.md`.
- Kosten/Ideen erhalten: gemeinsame Ausgaben 50/50, Settlement-Gruppierung, Ordner mit abhakbaren Punkten und Linkvorschau. Vor Änderungen die bestehenden Specs/Pläne und Implementierung prüfen; historische Fehlerlisten nicht als aktuellen Zustand übernehmen. `loadSettlements()`, fehlerweiterreichendes `settle()` und Kosten-/Ideen-Deep-Links sind im Code vorhanden. Gerätetests mit beiden Konten sowie RLS/Grants, Zeitstempel, Web-Parsing, Benachrichtigungen, Reise-Fortschritt und Lösch-Anfrage nur bei tatsächlicher Durchführung als bestätigt ausweisen.

## Geheimnisse, Build und Übergabe

- Öffentliches Repository: keine persönlichen Hintergründe, echten Konten/Termine, privaten Dokumentverweise oder Zugangsdaten aufnehmen.
- Secrets nur in ignorierter `local.properties`, über `BuildConfig` bereitstellen. Keys: `selli.googleServerClientId`, `selli.icsFeedUrl`, `selli.melliIcsFeedUrl`, `selli.placesApiKey`, `selli.supabaseUrl`, `selli.supabaseAnonKey`, `selli.mapsApiKey`, `selli.signing.storeFile`/`storePassword`/`keyAlias`/`keyPassword`. Keine Werte in Code/Anweisungen. Der feste Debug-Signaturschlüssel liegt außerhalb des Repos und muss gesichert bleiben; Verlust ändert den SHA-1.
- `./gradlew assembleDebug` und `./gradlew testDebugUnitTest`.
- Nach abgeschlossener Entwicklungsaufgabe mit grünem Build/Tests `app/build/outputs/apk/debug/app-debug.apk` nach `selli.apk` im Root kopieren und alte Fassung dort ersetzen. Einziger Übergabeort, kein Desktop und keine weiteren Kopien; `*.apk` bleibt ignoriert. Reine Anweisungspflege erfordert keinen neuen APK-Build.

## Abschluss

Ergebnis, durchgeführte Prüfungen und offene Punkte knapp berichten.

## Orchestrator und Sub-Agents

- Standardmäßig führt ein starkes, aktuell verfügbares Modell als Orchestrator: Auftrag verstehen, planen, Arbeit aufteilen, Ergebnisse integrieren und Abschluss verantworten. Tatsächlich gewähltes Modell prüfen; eine nicht mögliche Modellumschaltung offenlegen.
- Für Umsetzungen mehrere KIs unterschiedlicher Anbieter einsetzen. Aufgaben einschließlich UI, Design, Logik, Tests und Dokumentation nach Eignung und Verfügbarkeit verteilen. Bei einem Wechsel den Arbeitsstand übergeben und auf parallele Änderungen achten.
- Bei größeren Umsetzungen prüft eine unbeteiligte KI eines anderen Anbieters den konkreten Stand und wesentliche Korrekturen. Befunde und offene Punkte im Arbeitsstand festhalten. Ist diese Prüfung nicht möglich, den Grund nennen und die Abnahme als „Prüfung ausstehend“ kennzeichnen.
- Pro Delegation Modell und Denkaufwand ausdrücklich wählen: leicht für mechanische Aufgaben, leistungsfähig für Umsetzung, stark für Architektur, schwierige Fehler und kritische Prüfung. Verfügbarkeit beim Anbieter prüfen; Auswahl und Abweichungen anhand der Laufmetadaten offenlegen. Bei Codex den verfügbaren Skill `codex-modellwahl` beachten.
- Teilaufträge nennen Ziel, nötigen Kontext, zuständige Dateien, Grenzen und Prüfkriterien. Unabhängige Aufgaben parallel bearbeiten, konkurrierende Dateiänderungen vermeiden. Orchestrator prüft die Ergebnisse; bei größerer Arbeit Übergaben im Projekt dokumentieren. Fehlende Sub-Agent-Funktionen offenlegen.

## Gemeinsame KI-Arbeitsweise

- Nur AGENTS.md pflegen; CLAUDE.md importiert sie. Antigravity liest AGENTS.md nativ.
- Zum Einstieg [Projektkarte](docs/projektkarte.md), die dort benannte Statusquelle und nur auftragsrelevante Unterordnerregeln lesen; Wurzel auch ohne Git ausdrücklich feststellen.
- Vor Änderungen vorhandene lokale Arbeit erhalten und Zuständigkeiten bei paralleler Arbeit klären. Die Pflege- und Bereinigungsregeln in der Projektkarte gelten bei Änderungen.
- Zum Abschluss nur den entwicklungs- bzw. arbeitsrelevanten aktuellen Stand, nächste Schritte, Prüfungen und betroffene Doku/Links nachführen.
- Dokumentation schlank halten: nur Informationen für Weiterentwicklung, Fehlersuche, Prüfung oder sicheren Betrieb festhalten; bei Fachprojekten nur für die weitere Arbeit nötiges Wissen. Je Information eine maßgebliche Quelle. Bestehende Einträge aktualisieren statt Sitzungsberichte anzuhängen; keine Chatprotokolle, redundanten Zusammenfassungen, Code-Nacherzählungen oder vorsorglichen Dokumente. Kurze Einstiege, Details nur bei Bedarf thematisch verlinken. Bei Änderungen Überholtes und Dopplungen bereinigen, Links prüfen; Originale und notwendige Nachweise erhalten.
- Import-/Linkprüfung und tatsächliches Laden in frischen KI-Sitzungen getrennt ausweisen.
