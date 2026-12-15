# Refaktoryzacja Modułu Pojedynku (Duel)

Podział monolitycznego pliku `DuelScreen.kt` (1406 linii) na cztery czyste, wyspecjalizowane pliki w pakiecie `ui/screens/duel/`:
1. `DuelLobbyContent.kt` - Zarządzanie pokojem, zaproszeniami, gotowością i wyszukiwarką playlist.
2. `DuelGameContent.kt` - Rozgrywka w rundzie (15s zgadywanie, pociągające punkty, podpowiedzi, faza Reveal).
3. `DuelSummaryContent.kt` - Podsumowanie meczu, animacja zwycięzcy, rozwijana historia rund.
4. `DuelRootScreen.kt` (lub `DuelScreen.kt`) - Główny koordynator stanów meczu.

## Proposed Changes

### [New Package: ui/screens/duel]
#### [NEW] [DuelLobbyContent.kt](file:///C:/Users/koxku/Desktop/studia/Aplikacja/guess-the-beat/guess-the-beat/app/src/main/java/com/example/guessthebeat/ui/screens/duel/DuelLobbyContent.kt)
#### [NEW] [DuelGameContent.kt](file:///C:/Users/koxku/Desktop/studia/Aplikacja/guess-the-beat/guess-the-beat/app/src/main/java/com/example/guessthebeat/ui/screens/duel/DuelGameContent.kt)
#### [NEW] [DuelSummaryContent.kt](file:///C:/Users/koxku/Desktop/studia/Aplikacja/guess-the-beat/guess-the-beat/app/src/main/java/com/example/guessthebeat/ui/screens/duel/DuelSummaryContent.kt)
#### [NEW] [DuelScreen.kt](file:///C:/Users/koxku/Desktop/studia/Aplikacja/guess-the-beat/guess-the-beat/app/src/main/java/com/example/guessthebeat/ui/screens/duel/DuelScreen.kt)

## Verification Plan
- Uruchomienie kompilacji Gradle: `app:assembleDebug`.
- Weryfikacja działania trybu Duel.
