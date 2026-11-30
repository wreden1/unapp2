# UnApp2 – AI-appbyggare för Android

UnApp2 är renodlat till en enda huvudfunktion: att hjälpa användaren skapa Android-appar med lokal AI.

## Det som finns kvar
- Native Android-app byggd med Kotlin och Jetpack Compose.
- AppForge som enda huvudgränssnitt.
- Beskrivning av appidé, tillåtna behörigheter samt egna tillåtna/förbjudna regler.
- Lokal Qwen-modell via llama.cpp efter att modellen laddats ner.
- Lokal lagring av appprojekt och appspecifikationer.
- Källkodsgenerator som skapar ett Android Studio-projekt med Gradle, manifest, Kotlin/Compose-skärmar och README.
- Första riktiga funktionsmallen: miniräknare med inmatning, fyra räknesätt, parenteser, decimaler och säker beräkning av matematiska uttryck.
- Export av det genererade projektet som ZIP via Androids filväljare.
- Nuvarande APK-byggning för genererade projekt sker via GitHub Actions. En övergång till lokal APK-byggning på telefonen är beslutad och dokumenterad i [OFFLINE_BUILD_PLAN.md](OFFLINE_BUILD_PLAN.md).
- GitHub-token krypteras lokalt med Android Keystore och kan kopplas från i appen.
- Varje exporterat projekt innehåller nu `.github/workflows/build-apk.yml` för automatiskt APK-bygge i GitHub Actions.
- GitHub Actions-workflow för att bygga UnApp2:s egen test-APK.

## Borttaget
- Character Studio och karaktärschatt.
- Fristående bildgenerering och dess modellnedladdare.
- Bildgenereringens dokumentation och separata byggworkflow.
- Den gamla startsidan med allmän chatt, sparade idéer och övriga funktionskort.

## Offlinebygge – pågående ombyggnad
Målet är att AI, projektgenerering, APK-kompilering och signering ska köras lokalt på telefonen utan GitHub eller byggserver. Den lokala AI-motorn finns redan; den lokala APK-byggmotorn är ännu inte integrerad. GitHub-bygget behålls tillfälligt som utvecklings-/reservväg tills lokal APK-byggning är verifierad på Galaxy S22 Ultra. Se [OFFLINE_BUILD_PLAN.md](OFFLINE_BUILD_PLAN.md) för steg och acceptanskriterier.

## Aktuell begränsning
Källkodsgeneratorn kan skapa startprojekt med skärmar, texter, knappar och enkel lokal navigation. Tomma AI-skärmar filtreras bort. Miniräknare har en särskild funktionsmall med inmatning, fyra räknesätt, parenteser, rensa, radera och resultatberäkning. Övriga önskemål kan fortfarande bli enbart gränssnitt eller knappfeedback; generatorn kan ännu inte automatiskt implementera godtyckliga avancerade funktioner eller ansluta externa tjänster. APK för ett genererat projekt byggs i GitHub Actions. Efter en engångsanslutning till GitHub kan användaren trycka på **Bygg APK automatiskt** i UnApp2. Appen laddar upp projektet till en separat bygg-branch, startar workflowen, väntar på resultatet och hämtar APK-artefakten. APK-filen kan sedan sparas via Androids filväljare. Själva kompileringen sker i GitHubs molnmiljö, inte på telefonen.

### GitHub-anslutning för APK-bygge
Skapa en finmaskig personal access token för endast repositoryt `wreden1/unapp2` med behörigheterna **Contents: Read and write** och **Actions: Read and write**. Klistra in token i UnApp2 under **Anslut GitHub**. Token krypteras med Android Keystore och lagras lokalt på enheten. Dela aldrig token med någon annan. Koppla från den i appen när du vill återkalla den lokala lagringen; återkalla även token i GitHub om den inte längre ska användas.

Varje byggning använder en separat branch med namnet `build-app-*`. Vid lyckat bygge hämtas APK-filen och bygg-branchen tas bort.

## Lokal AI
AI-modellen laddas ner första gången och körs därefter lokalt på enheten. Första nedladdningen kräver internet. Appens AI-inferens är avsedd att fungera offline efter nedladdningen.

## Bygg UnApp2:s test-APK
Öppna GitHub-repositoryt och gå till **Actions**. Kör workflowen **Build UnApp APK**. När bygget lyckas laddar du ner artefakten **UnApp-debug-apk** och installerar APK-filen på Android.

Detta bygger själva UnApp2-appen. Det bygger inte automatiskt APK-filer för alla appar som användaren beskriver i AppForge.


## Offline-mål för appen

UnApp ska användas utan GitHub-konto, token, uppladdning eller molnbyggning. Den lokala AI:n körs på telefonen när språkmodellen har laddats ned. Den lokala APK-byggmotorn är ännu inte färdig; därför är APK-exporten tillfälligt avstängd i appen. GitHub Actions används endast för att bygga och distribuera själva UnApp under utvecklingen, inte av slutanvändaren.
