# Lokal APK-byggare – teknisk grund

Status: teknisk undersökning och avgränsning, inte en färdig byggmotor.

## Varför den nuvarande planen behöver preciseras

AppForge genererar i dag Kotlin-kod med Jetpack Compose. En pipeline med enbart AAPT2 + ECJ + D8 + apksig kan bygga Java-baserade Android-appar, men kan **inte** kompilera den Kotlin/Compose-kod som AppProjectGenerator producerar. Vi får inte visa en Java-pipeline som om den redan kunde bygga nuvarande projekt.

## Vald riktning

Behåll Kotlin/Compose som projektformat och bygg en ARM64-verktygskedja som kan köras direkt på Android Runtime (ART):

1. Kotlin-kompilatorn (kotlinc) och Compose compiler-plugin, konverterade/paketerade för körning på ART.
2. Android API-plattformens `android.jar` för kompilering och AAPT2-länkning.
3. AAPT2 för Android-resurser och manifest.
4. D8 för att konvertera kompilerade JVM-klasser till DEX.
5. APK-packning, zipalign och apksig för signering och verifiering.
6. Androids Storage Access Framework för att spara APK:n, och PackageInstaller för att erbjuda installation.

Verktygen ska antingen levereras i installationspaketet eller installeras en gång med kontrollerade SHA-256-kontroller. För strikt offline från första start måste de levereras i installationspaketet. Ingen GitHub-token, Actions-workflow eller byggserver får ingå i appens byggflöde.

## Genomförandeordning

### A. Lås en fungerande verktygsversion
- Välj och dokumentera kompatibla versioner av Kotlin, Compose compiler, Android API, AAPT2, D8, zipalign och apksig.
- Dokumentera licens och ursprung för varje komponent.
- Bygg ett litet reproducerbart verktygspaket för ARM64/ART.
- Verifiera att varje Java/Kotlin-verktyg faktiskt startar på Android 13+ utan JVM på PATH.

### B. Bygg ett vertikalt test
- Skapa en minimal Kotlin/Compose-app utan externa Maven-beroenden.
- Kompilera Kotlin + Compose till class-filer.
- Konvertera class-filer till DEX.
- Länka manifest och resurser, packa och signera APK:n.
- Kör signaturverifiering och installera test-APK:n på en fysisk ARM64-telefon.

### C. Integrera i UnApp2
- Lägg verktyg och plattform i appens privata lagring eller assets.
- Implementera LocalApkBuilder med bakgrundsjobb, bygglogg, avbrytning och tydliga fel.
- Visa verktygsstatus: saknas, installerar, redo, bygger, klart eller fel.
- Spara APK med filväljaren.
- Behåll ZIP-exporten som reserv.

### D. Ta bort GitHub-byggvägen
Ta bort token, API-klient, Actions-APK-knapp och workflow först när A–C är testade på telefon. GitHub kan fortfarande användas av utvecklaren för källkodsversionering; det är inte en körningsberoende i den färdiga appen.

## Viktiga begränsningar

- Ett lokalt APK-bygge betyder inte automatiskt att alla Android-/Gradle-projekt kan byggas. Första versionen ska stödja den begränsade projektstruktur som AppForge själv genererar.
- Externa Maven-/AAR-beroenden, KSP, NDK och godtyckliga Gradle-plugins ingår inte i första versionen.
- Verktyg från projekt med GPL-licens får inte kopieras in utan att UnApp2:s licens och källkodsåtaganden först har beslutats. Tekniska idéer kan undersökas separat; kodåteranvändning kräver licensgranskning.
- Innan test på fysisk enhet är godkänt ska UI:t uttryckligen säga att lokal APK-byggning är under utveckling. Ingen knapp får ge sken av att en APK har skapats.

## Godkännandekrav

1. Byggning fungerar på Galaxy S22 Ultra/ARM64 med nätverket avstängt efter att verktygspaketet installerats.
2. Minst en enkel genererad Compose-app och miniräknaren byggs till riktiga APK-filer.
3. APK-signaturen verifieras och filen kan installeras.
4. Fel visas med begriplig bygglogg; inga falska framgångsmeddelanden.
5. Inga GitHub API-anrop, PAT-uppgifter eller Actions används för att bygga användarens appar.
