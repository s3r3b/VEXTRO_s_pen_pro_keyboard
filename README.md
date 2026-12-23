# VEXTRO S Pen Pro Keyboard

Klawiatura Android do pisania rysikiem, zbudowana pod S Pen (testowana na Galaxy S23 Ultra).
Powstała, bo wbudowane mini-okno pisania odręcznego w klawiaturze Samsunga jest za małe
i niewygodne — ta klawiatura ma rozmiar normalnej klawiatury QWERTY i zachowuje się
jak okno w Windows.

Część ekosystemu **VEXTRO Lab**.

## Funkcje

- **Pływająca płytka** w stylu szczotkowanego ciemnego aluminium z cyjanową linią świetlną
- **Przesuwanie** jak pasek tytułu okna — chwytasz uchwyt na środku górnego paska
- **Rozciąganie** uchwytem w prawym dolnym rogu (w górę = wyższa, w dół = niższa,
  dolna krawędź stoi w miejscu)
- **Lock** — kłódka blokująca przesuwanie i rozciąganie
- **Dock** — powrót do pełnej szerokości na dole ekranu
- **Rozpoznawanie pisma** ML Kit Digital Ink (domyślnie `pl-PL`, przełącznik PL/EN),
  rozpoznawanie po pauzie w pisaniu, nie po każdej literze
- **Atrament** rysowany warstwą Canvas (zawsze widoczny) + natywny renderer OpenGL ES
  front-buffer w C++ do gestów (flick w lewo = backspace)
- Hover rysika nie rysuje — atrament startuje dopiero przy kontakcie z ekranem

## Architektura

- Kotlin + Jetpack Compose (pasek narzędzi), serwis IME `SPenInputMethodService`
- Płytka jest widokiem wewnątrz pełnoekranowego, przezroczystego okna IME;
  `onComputeInsets` ogranicza obszar dotykowy do prostokąta płytki, więc dotyk
  poza nią trafia do aplikacji pod spodem
- C++ / JNI: renderer front-buffer, procesor gestów, predykcja ruchu
- ML Kit Digital Ink Recognition do rozpoznawania pisma

## Budowanie

Wymagania: Android Studio, **JDK 21** (Gradle w tym projekcie nie obsługuje Javy 25 —
jeśli Android Studio zaktualizowało wbudowane JDK, pobierz JDK 21 w
Settings → Build Tools → Gradle → Gradle JDK → Download JDK).

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jbr-21.0.13.1"
.\gradlew.bat assembleDebug
```

APK: `app\build\outputs\apk\debug\app-debug.apk`

Uwagi:
- Tylko `arm64-v8a`, `minSdk 35`
- Flagi kompilatora C++ to `-march=armv8-a` — **nie** podnosić do `armv9-a`:
  Snapdragon 8 Gen 2 (S23 Ultra) nie ma tych instrukcji i apka umiera SIGILL-em
  przy pierwszym dotknięciu rysikiem

## Roadmapa

- [ ] Uczenie się charakteru pisma jak Gboard: kontekst z tekstu przed kursorem
      (precontext ML Kit), pasek kandydatów, pamięć poprawek, słownik osobisty
- [ ] Automatyczna spacja po rozpoznanym słowie
- [ ] Ustawienia po polsku, suwaki w dp zamiast px
- [ ] Obniżenie `minSdk` po weryfikacji użytych API
- [ ] Testy automatyczne

## Licencja

Projekt prywatny VEXTRO Lab.
