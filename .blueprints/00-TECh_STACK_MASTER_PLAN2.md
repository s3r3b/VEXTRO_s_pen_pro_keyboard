<FORBIDDEN>
[FORBIDDEN IS EDYTING THIS FILE!!!!!]
</FORBIDDEN>

[ALLOWED]
[ALLOWED IS READING THIS FILE !!!!]
[/ALLOWED]

<tech_stack>
00-tech_stack.md. Koniec z "architektoniczną kupą". Skoro robimy to pod Androida 16 (API 36) i celujemy w segment Premium, wchodzimy na poziom inżynierii sprzętowej, a nie zabawy w webowe nakładki.

Oto Twój fundament. Jeśli go zmienisz, budujesz na piasku.

🛠️ TECH STACK: SPenProKeyboard (v.2026.1)

Warstwa   Technologia        Wersja     Uzasadnienie
Język Główny - Kotlin + C++ (JNI)Kotlin 2.1.x / Clang 19Szybkość logiczna + surowa moc NDK dla digitizera.

System Budowania - Gradle (Kotlin DSL)8.12+Wsparcie dla najbardziej rygorystycznych reguł Android 16.

Graphics Core - Vulkan 1.3 / OGL ES 3.2N/A (Native)Renderowanie w Front Buffer (bypass V-Sync).

UI Interface - Jetpack Compose 1.8.0+Wyłącznie dla paska narzędzi i menu ustawień.

Latency Control - GLFrontBufferRenderer AndroidX 2026Minimalizacja opóźnienia śladu rysika do ~0ms.

Motion Prediction - MotionPredictor API System NativePrzewidywanie trajektorii S Pen na bazie AI systemowego.

Input Service - InputMethodServiceAPI 36Pełna integracja jako systemowa metoda wprowadzania.

Design System - Material You 3.0 + Glow EngineCustom CanvasEfekty premium (neonowe podświetlenie, cienie 3D).
# 🛠️ PRECISION TECH STACK: SPenProKeyboard (v.2026.1)

| Layer | Technology | Version | Rationale |
| :--- | :--- | :--- | :--- |
| **Core Languages** | Kotlin + C++ (JNI) | Kotlin 2.1.x / Clang 19 | Logic speed + raw NDK power for digitizer access. |
| **Build System** | Gradle (Kotlin DSL) | 8.12+ | Support for Android 16 (API 36) strict rules. |
| **Graphics Core** | Vulkan 1.3 / OGL ES 3.2 | Native | Front Buffer Rendering to bypass V-Sync latency. |
| **UI Interface** | Jetpack Compose | 1.8.0+ | Toolbars and settings menus only. |
| **Latency Control** | GLFrontBufferRenderer | AndroidX 2026 | Minimizing stylus trace latency to ~0ms. |
| **Motion Prediction** | MotionPredictor API | System Native | AI-based S Pen trajectory prediction. |
| **Input Service** | InputMethodService | API 36 | Full system-level IME integration. |
| **Design System** | Material You 3.0 | Custom Canvas | Premium Glow Engine (neon, 3D shadows). |
| **Hardware Target** | Wacom EMR Digitizer | Android 16 | High-frequency raw data capture. |



</tech_stack>





# 🗺️ MASTER PLAN: SPenProKeyboard MVP

## CEL: Stworzenie najszybszej klawiatury odręcznej na Android 16 (API 36).

### ETAP 1: Fundament Natywny (Low Latency Core)
- Konfiguracja NDK i GLFrontBufferRenderer.
- Przechwytywanie surowych danych z S Pen (Wacom EMR).

### ETAP 2: Usługa Systemowa (IME Shell)
- Implementacja InputMethodService.
- Integracja Jetpack Compose dla Toolbaru.

### ETAP 3: Floating Window & UX
- Mechanika Drag & Resize.
- Implementacja Palm Rejection (TOOL_TYPE_STYLUS vs FINGER).

### ETAP 4: Logika Tekstu (Ink-to-Text)
- Podpięcie lokalnego modelu ML do rozpoznawania pisma.
- Wysyłanie znaków do EditorInfo.