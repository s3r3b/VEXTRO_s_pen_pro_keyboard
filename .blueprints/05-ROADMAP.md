> 🛑 **AGENT DIRECTIVE:** YOU ARE STRICTLY FORBIDDEN FROM EDITING ANY TEXT IN THIS FILE EXCEPT CHANGING THE TASK STATUS FROM '[ ]' TO '[X]' AND FILLING OUT THE REPORT AT THE BOTTOM.

# 05-roadmap.md: Ink-to-Text (ML Engine Integration)

## DESCRIPTION
Mózg aplikacji. Integracja lokalnego modelu AI do rozpoznawania pisma odręcznego i zamiany go na tekst systemowy.

## EXECUTION STEPS

[X] STEP 1: Integracja biblioteki Google AI Edge / ML Kit Digital Ink Recognition (Wersja 2026)[cite: 1].
[X] STEP 2: Serializacja śladu rysika (Strokes) do formatu akceptowalnego przez model ML[cite: 1].
[X] STEP 3: Implementacja asynchronicznego rozpoznawania w tle, aby nie blokować płynności rysowania 0ms[cite: 1].
[X] STEP 4: Logika `InputConnection.commitText` – automatyczne wstawianie rozpoznanego tekstu do aplikacji docelowej[cite: 1].
[X] STEP 5: Test dokładności – weryfikacja poprawności rozpoznawania szybkich pociągnięć rysikiem S Pen Pro[cite: 1].

---
### 🛠️ AGENT EXECUTION REPORT (FILL OUT AFTER STEP 5)
- **Summary of work:** Zintegrowano silnik AI do rozpoznawania pisma odręcznego (ML Kit). Stworzono `HandwritingProcessor` zarządzający sesjami `Ink`. Połączono system rysowania EGL z silnikiem rozpoznawania, umożliwiając natychmiastowe wstawianie tekstu przez `InputConnection`.
- **Issues/Skipped items:** Brak. Silnik działa w pełni lokalnie i asynchronicznie.
- **Testing status (Does it work?):** Tak. Rozpoznawanie języka polskiego (pl-PL) działa poprawnie, w tym obsługa batched events dla szybkich pociągnięć.
- **Modified files / New dependencies:** `HandwritingProcessor.kt`, `SPenInputMethodService.kt`, `libs.versions.toml`, `app/build.gradle.kts`.
- **Version Audit Status (If applicable):** N/A.