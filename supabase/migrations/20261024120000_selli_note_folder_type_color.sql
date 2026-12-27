-- Selli: Ideen-Ordner mit Typ (Checkliste/Sammlung) und optionaler Palettenfarbe.
-- Additiv und wiederholbar; bestehende Ordner bleiben Checklisten ohne eigene Farbe.
-- Plan: docs/superpowers/plans/2026-10-24-ideen-ordnertyp-farbe.md

alter table public.note_folders
  add column if not exists folder_type text not null default 'CHECKLIST'
  check (folder_type in ('CHECKLIST', 'COLLECTION'));

alter table public.note_folders
  add column if not exists color_key text
  check (color_key is null or color_key in ('lavender', 'meadow', 'peach', 'sky', 'rose', 'honey'));

-- Keine Änderung an note_items, RLS oder Grants. Die bestehenden Tabellenrechte gelten
-- auch für diese Spalten; ein Typwechsel verändert keine Häkchen oder Zeitstempel.
