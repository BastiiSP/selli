# Ideen: Ordnertyp (Checkliste/Sammlung) und Ordnerfarbe

Ziel: Jeder Ideen-Ordner hat einen Typ (`CHECKLIST` | `COLLECTION`) und eine Farbe aus einer festen Palette. Beides wird beim Anlegen und Bearbeiten gewählt, in Supabase gespeichert und über beide Konten synchronisiert.

Ausgangslage: `note_folders(id, name, created_by, created_at)`, `note_items` (mit `is_checked`/`checked_at`). Code: `domain/model/NoteFolder.kt`, `data/notes/NoteFolderRow.kt`, `data/notes/SupabaseNoteRepository.kt`, `domain/repository/NoteRepository.kt`, `ui/preview/PreviewDependencies.kt`, `ui/ideen/{IdeenViewModel,IdeenScreen,NoteItemSection}.kt`, Tests `IdeenViewModelTest`, `NoteFolderRowTest`. Im Working Tree liegen unabhängige, nicht committete Standort-Änderungen (`*/location/*`); diese NICHT anfassen. Nichts committen.

Abweichend von der üblichen Dateizuständigkeit setzt Codex für diesen Auftrag auch die UI-Dateien um; die Gestaltung ist unten vorgegeben, es gibt keine eigenen Designentscheidungen.

## 1. Datenbank (neue Migration, additiv)

Neue Datei `supabase/migrations/20261024120000_selli_note_folder_type_color.sql`, idempotent:

- `alter table public.note_folders add column if not exists folder_type text not null default 'CHECKLIST' check (folder_type in ('CHECKLIST','COLLECTION'));`
- `alter table public.note_folders add column if not exists color_key text;` — NULL = bisherige Standarddarstellung (bestehende Ordner bleiben so). Check-Constraint: `color_key is null or color_key in (<Palette-Schlüssel>)`.
- Keine Änderung an RLS-Policies, Grants oder Tabellen außer diesen Spalten; Zugriffsrechte dürfen nicht erweitert werden. `note_items` bleibt unverändert, `is_checked`/`checked_at` werden beim Typwechsel nie angefasst.
- Kopfkommentar im Stil der bestehenden Migrationen. Die Migration wird NICHT angewendet (kein Supabase-MCP, keine CLI gegen das Remote-Projekt).

Übergangsverträglichkeit: Alte App-Version ohne die Spalten funktioniert weiter (Default `CHECKLIST`, Spalten werden von ihr nicht gelesen/geschrieben). Neue App gegen altes Schema: Lesen darf nicht abstürzen. Die Row-Felder haben deshalb Defaults (`folderType = "CHECKLIST"`, `colorKey = null`), `Json`-Konfiguration beachten (`ignoreUnknownKeys`/`coerceInputValues` prüfen). Beim Schreiben von Typ/Farbe gegen ein noch nicht migriertes Schema muss ein klarer, sichtbarer Fehler entstehen (vorhandenes `cloudActionMessage`-Muster), kein stilles Verschlucken. Beim Anlegen werden die neuen Spalten immer mitgesendet; das Schema muss also vor Auslieferung migriert sein — im Code als KDoc/Kommentar an der Row vermerken.

## 2. Domain / Data

- `domain/model/NoteFolder.kt`: `enum class NoteFolderType { CHECKLIST, COLLECTION }`, `enum class NoteFolderColor` (Schlüssel = `color_key`) und `NoteFolder.type: NoteFolderType = CHECKLIST`, `NoteFolder.color: NoteFolderColor? = null`.
- Palette (6 Einträge, Schlüssel klein/snake-case): `lavender`, `meadow`, `peach`, `sky`, `rose`, `honey`. Pro Eintrag ein deutscher Name (z. B. Lavendel, Wiese, Pfirsich, Himmel, Rosé, Honig) plus Light-/Dark-Akzentfarbe plus Soft-Ton für Hintergründe. Definition der Farbwerte in `ui/theme/Color.kt` (neue Konstanten, bestehende nicht ändern), warm und gedämpft passend zu Selli; Dark-Varianten entsättigt und heller (nicht invertiert). Domain enthält nur Schlüssel + Namen, keine Compose-Farben.
- Unbekannter/fehlender `folder_type` → `CHECKLIST`, unbekannter `color_key` → `null` (kein Verwerfen des Ordners in `toDomain()`).
- `NoteFolderRow`: `folder_type`, `color_key` ergänzen (Serialisierung inkl. `from()`/`toDomain()`).
- `NoteRepository`: `addFolder(name, createdBy, type, color)` und eine Methode zum Aktualisieren von Name, Typ und Farbe in einem Schreibvorgang (`updateFolder(id, name, type, color)`); `renameFolder` darf entfallen oder delegieren. Alle Implementierungen/Fakes (Supabase, Preview, Tests) anpassen. Typ-/Farbänderung schreibt ausschließlich `note_folders`, niemals `note_items`.
- Das Laden der Ordner holt die neuen Spalten mit (kein Spalten-Whitelist-Select vorhanden: prüfen).

## 3. UI-Verhalten (Gestaltung)

Gemeinsamer Ordner-Dialog (bestehender `NameInputSheet`) wird zum Ordner-Sheet für Anlegen und Bearbeiten: Name, Typwahl, Farbwahl, Speichern. Menüpunkt „Umbenennen“ wird zu „Bearbeiten“.

- **Typwahl:** zwei gleichwertige Optionen als `SingleChoiceSegmentedButtonRow` oder zwei Auswahlkarten, Beschriftung „Checkliste“ und „Sammlung“, je mit Icon und einzeiliger Erklärung („Einträge abhaken“ / „Einträge nur sammeln“). Neu: Vorauswahl Checkliste. Beim Bearbeiten ist der aktuelle Typ vorgewählt. Ein kurzer Hinweis im Sheet beim Wechsel zu Sammlung: „Häkchen bleiben gespeichert und erscheinen bei Checkliste wieder.“
- **Farbwahl:** Reihe/Raster aus 6 runden Farbfeldern (min. 48 dp Touchfläche) plus ein siebtes Feld „Standard“ (= keine Farbe, neutrales Selli-Symbol). Gewählte Farbe: dicker Ring in `onSurface` plus Häkchen-Icon im Feld (nicht nur Farbe) und `semantics { selected = true; contentDescription = "<Farbname>, ausgewählt" }`. Alle Felder haben Farbnamen als contentDescription, die Auswahl ist über `Role.RadioButton` auslesbar. Darüber eine Live-Vorschau: kleine Ordnerkarte (Symbol + Name + Typ-Untertitel) in der gewählten Farbe, aktualisiert sich beim Tippen und Wählen.
- **Ordnersymbol:** Jeder Ordner zeigt links in der Kopfzeile ein Material-Icon (`Icons.Default.Folder` o. Ä. aus den bereits verwendeten Icon-Artefakten; keine neue Icon-Bibliothek) in einer runden Fläche: Fläche = Soft-Ton der Farbe, Icon = Akzentfarbe. Ohne Farbe: bisherige neutrale Darstellung (`surfaceVariant`/`onSurfaceVariant`). Der Typ unterscheidet sich zusätzlich durch das Symbol (Checkliste: `Icons.Default.Checklist` falls vorhanden, sonst `Icons.Default.CheckCircle`-Variante; Sammlung: `Icons.Default.Folder`/`Bookmarks`) — so ist der Typ nicht nur durch Farbe erkennbar.
- **Dezenter Akzent:** Ordnerkarte bekommt links einen 4-dp-Streifen in der Akzentfarbe (nur bei gesetzter Farbe), Untertitel/„Hinzufügen“-Button bleiben in Standardfarben. Keine eingefärbten Textflächen; Text bleibt `onSurface`/`onSurfaceVariant` auf `surface`, damit Kontrast in Light/Dark gesichert ist. Falls Text oder Icon doch direkt auf Akzent-/Soft-Fläche liegt: `onAccentColor()` bzw. passende On-Farbe verwenden, nie hartes `Color.White`.
- **Kopfzeilen-Untertitel:** Checkliste: „N offen“ (wie bisher). Sammlung: „N Einträge“ (Singular „1 Eintrag“), kein Erledigt-Zähler.
- **Ordneransicht/Inhalt Checkliste:** unverändert (Checkboxen, Durchstreichen, offene Punkte oben, Erledigt-Gruppierung mit Zähler).
- **Ordneransicht/Inhalt Sammlung:** alle Punkte in einer Liste, Reihenfolge nach `created_at` absteigend wie bisher, ohne Checkbox, ohne Durchstreichen, ohne „Erledigt (n)“-Bereich. Ehemals abgehakte Punkte erscheinen gleichberechtigt und normal gefärbt. Zeilenbündig statt Checkbox ein kleines Aufzählungs-Dot in Ordner-Akzentfarbe (oder neutral) mit passendem Einzug; Link-Vorschau-Einrückung entsprechend anpassen. Tippen auf den Eintrag öffnet wie bisher das Bearbeiten-Sheet; Bearbeiten/Löschen/Hinzufügen/Links/Vorschauen funktionieren unverändert. Für TalkBack in der Sammlung kein „Erledigt:“-Label.
- Einzelne Pfade, die „offen“ vs. „erledigt“ nutzen (z. B. `openCountByFolder`, Archiv-Expand-State, Deep-Link-Expand, Benachrichtigungen/Widgets falls sie Ordnerdaten nutzen: per Suche prüfen), müssen für Sammlungen korrekt bleiben; bestehende Zustände (`expandedArchiveFolderIds`) dürfen beim Typwechsel nicht verloren gehen oder Abstürze auslösen.
- Beim Typwechsel Checkliste→Sammlung→Checkliste ändert sich ausschließlich `note_folders.folder_type`; `is_checked`/`checked_at` der Punkte bleiben unangetastet (Repository darf in dem Fall keine Item-Updates ausführen).
- Texte deutsch, Selli-Ton (kurz, freundlich). Keine neuen Fonts/Assets. Keine Änderungen an Kalender, Standort, Kosten.

## 4. Tests (Codex schreibt/aktualisiert)

- `NoteFolderRowTest`: Mapping mit neuen Feldern, Defaults bei fehlendem Typ/Farbe, unbekannter Typ/Farbe → CHECKLIST/null, Roundtrip, JSON ohne die neuen Felder dekodierbar (Altbestand/altes Schema).
- Domain-/Palette-Test: eindeutige Schlüssel, Schlüssel == Constraint-Werte aus der Migration (Test liest die SQL-Datei oder prüft Liste gegen Konstante; Hauptsache Drift fällt auf).
- `IdeenViewModelTest`: Anlegen mit Typ/Farbe, Bearbeiten ändert Typ/Farbe/Name ohne Item-Aufrufe, Sammlung zeigt alle Punkte (auch ehemals abgehakte) ohne Archiv, Rückwechsel zeigt vorherige Häkchen, Fehlerpfad bei Schreibfehler.
- UI-nahe reine Logik (Untertitel „N offen“/„N Einträge“, Farbauswahl-Beschriftungen) als testbare Funktionen ausgliedern und testen.
- `./gradlew testDebugUnitTest` und `./gradlew assembleDebug` müssen grün sein. Falls Gradle in der Codex-Sandbox nicht läuft: ehrlich melden, nicht behaupten.

## 5. Erfolgskriterien (werden unabhängig geprüft)

1. Migration additiv, idempotent, ohne Policy-/Grant-Änderung; nicht angewendet.
2. Bestehende Ordner: Typ Checkliste, keine Farbe, Darstellung unverändert.
3. Beide Typen lassen sich anlegen und bearbeiten; Wechsel hin und zurück verändert keine Items.
4. Sammlung: keine Checkbox, kein Durchstreichen, kein Erledigt-Bereich/-Zähler; ehemals abgehakte sichtbar.
5. Farbauswahl mit Vorschau, nicht nur farblich markierte Auswahl, TalkBack-Beschriftung; Kontraste Light/Dark ok.
6. Farbe an Symbol und dezent als Akzent in der Ordnerkarte.
7. Typ und Farbe liegen in `note_folders` (gemeinsam für beide Konten); Neuladen bewahrt sie.
8. Links, Vorschauen, Item-Bearbeiten/Löschen, Ordner-Löschen unverändert.
9. Standort-Dateien unberührt, keine Commits, keine neuen Abhängigkeiten.
