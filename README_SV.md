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
- Varje exporterat projekt innehåller nu `.github/workflows/build-apk.yml` för automatiskt APK-bygge i GitHub Actions.
- GitHub Actions-workflow för att bygga UnApp2:s egen test-APK.

## Borttaget
- Character Studio och karaktärschatt.
- Fristående bildgenerering och dess modellnedladdare.
- Bildgenereringens dokumentation och separata byggworkflow.
- Den gamla startsidan med allmän chatt, sparade idéer och övriga funktionskort.

## Aktuell begränsning
Källkodsgeneratorn kan skapa startprojekt med skärmar, texter, knappar och enkel lokal navigation. Tomma AI-skärmar filtreras bort. Miniräknare har en särskild funktionsmall med inmatning, fyra räknesätt, parenteser, rensa, radera och resultatberäkning. Övriga önskemål kan fortfarande bli enbart gränssnitt eller knappfeedback; generatorn kan ännu inte automatiskt implementera godtyckliga avancerade funktioner eller ansluta externa tjänster. APK för ett genererat projekt byggs i GitHub Actions: exportera ZIP, lägg upp projektfilerna i ett GitHub-repository och kör workflowen **Build generated Android APK** under Actions. APK-filen hämtas sedan från workflowens artefakt. Det sker inte direkt på telefonen.

## Lokal AI
AI-modellen laddas ner första gången och körs därefter lokalt på enheten. Första nedladdningen kräver internet. Appens AI-inferens är avsedd att fungera offline efter nedladdningen.

## Bygg UnApp2:s test-APK
Öppna GitHub-repositoryt och gå till **Actions**. Kör workflowen **Build UnApp APK**. När bygget lyckas laddar du ner artefakten **UnApp-debug-apk** och installerar APK-filen på Android.

Detta bygger själva UnApp2-appen. Det bygger inte automatiskt APK-filer för alla appar som användaren beskriver i AppForge.
