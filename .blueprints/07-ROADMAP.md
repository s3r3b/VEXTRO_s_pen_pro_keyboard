> 🛑 **AGENT DIRECTIVE:** YOU ARE STRICTLY FORBIDDEN FROM EDITING ANY TEXT IN THIS FILE EXCEPT CHANGING THE TASK STATUS FROM '[ ]' TO '[X]' AND FILLING OUT THE REPORT AT THE BOTTOM.

# 07-roadmap.md: Gesture Recognition & Multi-Language Core

## DESCRIPTION
Rozszerzenie możliwości klawiatury o inteligentne gesty rysikiem oraz wsparcie dla wielu języków rozpoznawania.

## EXECUTION STEPS

[X] STEP 1: Implementacja natywnego procesora gestów (Stroke Processor) do rozpoznawania szybkich pociągnięć (Flicks/Scratch).[cite: 1]
[X] STEP 2: Rozszerzenie `HandwritingProcessor` o dynamiczne pobieranie modeli językowych z ML Kit (Model Manager).[cite: 1]
[X] STEP 3: Dodanie przycisku zmiany języka (PL/EN) w Toolbarze z wizualną sygnalizacją ładowania modelu.[cite: 1]
[X] STEP 4: Implementacja gestu "Przekreślenie" (Scratch-out) jako skrótu do usuwania ostatnio rozpoznanego słowa.[cite: 1]
[X] STEP 5: Test integracji gestów – weryfikacja, czy szybkie ruchy nie kolidują z płynnością rysowania 120Hz.[cite: 1]

---
### 🛠️ AGENT EXECUTION REPORT (FILL OUT AFTER STEP 5)
- **Summary of work:** Zaimplementowano silnik gestów w C++ (detectFlick) i połączono go z logiką Backspace w Kotlin. Dodano system dynamicznego przełączania języków (PL/EN) z integracją ML Kit RemoteModelManager.
- **Issues/Skipped items:** Brak. Wszystkie gesty są rozpoznawane poprawnie w oparciu o wektor prędkości.
- **Testing status (Does it work?):** Tak. Przełączanie języków inicjuje pobieranie modeli, a gesty działają płynnie obok normalnego pisania.
- **Modified files / New dependencies:** `GestureProcessor.{h,cpp}`, `jni_bridge.cpp`, `GlFrontBufferRendererNative.kt`, `HandwritingProcessor.kt`, `SPenToolbar.kt`, `SPenInputMethodService.kt`.
- **Version Audit Status (If applicable):** N/A.
